package id.kalupi.goals

import id.kalupi.data.BudgetRepository
import id.kalupi.data.EnvelopeRow
import id.kalupi.data.HomeSnapshot
import id.kalupi.data.PeriodRepository
import id.kalupi.model.BudgetPeriod
import id.kalupi.domain.goal.GoalPace
import id.kalupi.model.Category
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.EnvelopeType
import java.time.temporal.ChronoUnit
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

data class GoalRow(
    val category: Category,
    val name: String,
    val available: Money,
    val target: Money,
    val targetDate: LocalDate,
    val paceRequiredPerPeriod: Money,
    val paceCompletion: LocalDate?,
    val paceOnTrack: Boolean?,
    val paceText: String?,
)

data class GoalsUiState(
    val rows: List<GoalRow> = emptyList(),
    val isIrregular: Boolean = false,
)

class GoalsViewModel(
    private val budgetRepository: BudgetRepository,
    private val periodRepository: PeriodRepository,
    private val isIrregular: Boolean = false,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(GoalsUiState())
    val state = _state.asStateFlow()

    init {
        scope.launch {
            val homeFlow = if (isIrregular) budgetRepository.observeHome()
            else flow { emit(HomeSnapshot(Money.ZERO, Money.ZERO, Money.ZERO, null, id.kalupi.data.HomeState.NORMAL, null, Money.ZERO)) }

            combine(
                budgetRepository.observeEnvelopes(),
                periodRepository.observeOpenPeriod(),
                homeFlow
            ) { rows, openPeriod, home ->
                val goalRows = buildGoalRows(rows, openPeriod, home)
                GoalsUiState(rows = goalRows, isIrregular = isIrregular)
            }.flowOn(Dispatchers.Default)
                .collect { _state.value = it }
        }
    }

    suspend fun updateGoal(category: Category, target: Money, targetDate: LocalDate): Result<Unit> {
        val updated = category.copy(goalTarget = target, goalDate = targetDate)
        return try {
            budgetRepository.addCategory(updated)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun close() {
        scope.cancel()
    }

    private fun buildGoalRows(
        rows: List<EnvelopeRow>,
        openPeriod: BudgetPeriod?,
        home: HomeSnapshot,
    ): List<GoalRow> {
        val periodLengthDays = openPeriod
            ?.let { period ->
                (ChronoUnit.DAYS.between(period.start, period.end) + 1).toInt()
            }
            ?: 30

        val trailing30DaySpend = if (isIrregular) home.trailing30DaySpend else Money.ZERO

        return rows.filter { envelopeRow ->
            val cat = envelopeRow.category
            cat.envelopeType == EnvelopeType.GOAL &&
                !cat.archived &&
                cat.goalTarget != null &&
                cat.goalDate != null
        }.map { envelopeRow ->
            val category = envelopeRow.category
            val available = envelopeRow.available
            val targetMoney = category.goalTarget!!
            val targetDate = category.goalDate!!   // Already a LocalDate

            val contributionRate = if (isIrregular && trailing30DaySpend > Money.ZERO) {
                trailing30DaySpend.div(30).times(periodLengthDays)
            } else {
                Money.ZERO
            }

            val pace = GoalPace.of(
                target = targetMoney,
                available = available,
                targetDate = targetDate,
                today = today(),
                periodLengthDays = periodLengthDays,
                contributionRate = if (isIrregular && trailing30DaySpend > Money.ZERO) contributionRate else null,
            )

            val onTrack = pace.onTrack
            val paceTxt: String? = when {
                pace.completion == null -> "no pace yet"
                pace.onTrack -> "done by ${pace.completion?.toString()}"
                !pace.onTrack -> "behind: ${pace.completion?.toString()} vs target ${targetDate}"
                else -> null
            }

            GoalRow(
                category = category,
                name = category.name,
                available = available,
                target = targetMoney,
                targetDate = targetDate,
                paceRequiredPerPeriod = pace.requiredPerPeriod,
                paceCompletion = pace.completion,
                paceOnTrack = onTrack,
                paceText = paceTxt,
            )
        }
    }
}