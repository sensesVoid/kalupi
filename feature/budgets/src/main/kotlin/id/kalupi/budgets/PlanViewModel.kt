package id.kalupi.budgets

import id.kalupi.data.BudgetRepository
import id.kalupi.data.EnvelopeRow
import id.kalupi.data.PeriodRepository
import id.kalupi.model.Allocation
import id.kalupi.model.BudgetPeriod
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PaySchedule
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

data class PlanUiState(
    val readyToAssign: Money,
    val openPeriod: BudgetPeriod?,
    val groups: List<EnvelopeGroup>,
)

data class EnvelopeGroup(
    val type: EnvelopeType,
    val total: Money,
    val rows: List<EnvelopeRow>,
)

class PlanViewModel(
    private val periodRepository: PeriodRepository,
    private val budgetRepository: BudgetRepository,
    private val today: () -> LocalDate,
    private val now: () -> Instant = { Instant.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(PlanUiState(Money.ZERO, openPeriod = null, groups = emptyList()))
    val state: StateFlow<PlanUiState> = _state.asStateFlow()

    init {
        scope.launch {
            combine(
                periodRepository.observeOpenPeriod(),
                budgetRepository.observeEnvelopes(),
                budgetRepository.observeHome(),
            ) { openPeriod, rows, home ->
                PlanUiState(
                    readyToAssign = home.readyToAssign,
                    openPeriod = openPeriod,
                    groups = group(rows),
                )
            }.flowOn(Dispatchers.Default) // grouping leaves the collector's thread (Main in UI)
                .collect { _state.value = it }
        }
    }

    suspend fun assign(categoryId: String, amount: Money): Result<Unit> {
        val period = state.value.openPeriod
            ?: return Result.failure(IllegalStateException("no open period"))
        return try {
            budgetRepository.addAllocation(
                Allocation(categoryId, period.id, amount),
                openPeriodId = period.id,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun move(from: String, to: String, amount: Money): Result<Unit> {
        val period = state.value.openPeriod
            ?: return Result.failure(IllegalArgumentException("no open period"))
        if (amount <= Money.ZERO) {
            return Result.failure(IllegalArgumentException("move amount must be positive"))
        }
        if (from == to) {
            return Result.failure(IllegalArgumentException("cannot move to the same envelope"))
        }
        val ids = state.value.groups.flatMap { it.rows }.map { it.category.id }
        if (from !in ids || to !in ids) {
            return Result.failure(IllegalArgumentException("unknown envelope"))
        }
        return try {
            // shortcut: two writes are not one transaction, wrap when a second writer exists
            budgetRepository.addAllocation(
                Allocation(to, period.id, amount),
                openPeriodId = period.id,
            )
            budgetRepository.addAllocation(
                Allocation(from, period.id, -amount),
                openPeriodId = period.id,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resolveOverspend(categoryId: String, from: String): Result<Unit> {
        val row = state.value.groups.flatMap { it.rows }.singleOrNull { it.category.id == categoryId }
            ?: return Result.failure(IllegalArgumentException("unknown envelope $categoryId"))
        if (row.available >= Money.ZERO) {
            return Result.failure(IllegalArgumentException("nothing to cover"))
        }
        return move(from = from, to = categoryId, amount = -row.available)
    }

    suspend fun closePeriod(schedule: PaySchedule): Result<Unit> = try {
        periodRepository.closeOpenPeriod(schedule, now())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun ensurePeriod(paySchedule: PaySchedule) {
        scope.launch { periodRepository.ensureOpenPeriod(paySchedule, today()) }
    }

    fun close() {
        scope.cancel()
    }

    // Groups appear in EnvelopeType declaration order; empty types are omitted.
    private fun group(rows: List<EnvelopeRow>): List<EnvelopeGroup> =
        EnvelopeType.entries.mapNotNull { type ->
            val typed = rows.filter { it.category.envelopeType == type }
            if (typed.isEmpty()) {
                null
            } else {
                EnvelopeGroup(type, typed.fold(Money.ZERO) { total, row -> total + row.available }, typed)
            }
        }
}
