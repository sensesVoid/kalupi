package id.kalupi.transactions

import id.kalupi.data.TransactionRepository
import id.kalupi.data.TransactionRepository.TransactionCursor
import id.kalupi.model.Money
import id.kalupi.model.SignRules
import id.kalupi.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ActivityRow(
    val transaction: Transaction,
    val categoryName: String?,
    val accountName: String,
)

data class DayGroup(val date: LocalDate, val total: Money, val rows: List<ActivityRow>)

data class ActivityUiState(
    val groups: List<DayGroup> = emptyList(),
    val hasMore: Boolean = true,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class ActivityViewModel(
    private val transactionRepository: TransactionRepository,
    private val pageSize: Int = PAGE_SIZE,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {

    private val _state = MutableStateFlow(ActivityUiState())
    val state: StateFlow<ActivityUiState> = _state.asStateFlow()

    // Pages run one at a time; generation discards a page that refresh superseded.
    private val mutex = Mutex()
    @Volatile private var generation = 0
    private var loadJob: Job? = null

    private val rows = mutableListOf<Transaction>()
    private var cursor: TransactionCursor? = null

    fun refresh() {
        generation++
        loadJob?.cancel()
        _state.value = ActivityUiState(hasMore = true, isLoading = true)
        launchLoad(reset = true)
    }

    fun retry() {
        if (beginLoad(clearError = true)) {
            launchLoad(reset = false)
        }
    }

    fun loadMore() {
        if (beginLoad(clearError = false)) {
            launchLoad(reset = false)
        }
    }

    fun close() {
        scope.cancel()
    }

    // getAndUpdate is the atomic check-and-set, so two callers cannot both start a page.
    private fun beginLoad(clearError: Boolean): Boolean {
        val previous = _state.getAndUpdate { state ->
            if (state.isLoading || !state.hasMore || (state.error != null && !clearError)) {
                state
            } else {
                state.copy(isLoading = true, error = null)
            }
        }
        return !previous.isLoading && previous.hasMore && (previous.error == null || clearError)
    }

    private fun launchLoad(reset: Boolean) {
        val generationAtLaunch = generation
        loadJob = scope.launch {
            mutex.withLock {
                if (generationAtLaunch != generation) {
                    return@withLock
                }
                try {
                    if (reset) {
                        rows.clear()
                        cursor = null
                    }
                    val page = transactionRepository.page(cursor, pageSize)
                    val accountNames = transactionRepository.accountNames()
                    val categoryNames = transactionRepository.categoryNames()
                    if (generationAtLaunch != generation) {
                        return@withLock
                    }
                    rows += page
                    cursor = page.lastOrNull()?.let { TransactionCursor(it.date, it.createdAt, it.id) }
                    _state.value = ActivityUiState(
                        groups = group(rows, accountNames, categoryNames),
                        hasMore = page.size == pageSize,
                        isLoading = false,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A failed page must not leave the list stuck on "Loading…".
                    if (generationAtLaunch == generation) {
                        _state.value = _state.value.copy(
                            isLoading = false,
                            error = e.message ?: e.toString(),
                        )
                    }
                }
            }
        }
    }

    // Rows arrive newest first, so a LinkedHashMap keeps the day order.
    private fun group(
        rows: List<Transaction>,
        accountNames: Map<String, String>,
        categoryNames: Map<String, String>,
    ): List<DayGroup> {
        val byDay = LinkedHashMap<LocalDate, MutableList<Transaction>>()
        rows.forEach { byDay.getOrPut(it.date) { mutableListOf() } += it }
        return byDay.map { (date, dayRows) ->
            DayGroup(
                date = date,
                total = dayRows.fold(Money.ZERO) { acc, tx -> acc + tx.amount * SignRules.direction(tx.kind) },
                rows = dayRows.map { tx ->
                    ActivityRow(
                        transaction = tx,
                        categoryName = tx.categoryId?.let(categoryNames::get),
                        accountName = accountNames[tx.accountId] ?: tx.accountId,
                    )
                },
            )
        }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
