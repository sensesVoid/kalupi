package id.kalupi.transactions

import id.kalupi.data.TransactionRepository
import id.kalupi.data.TransactionRepository.TransactionCursor
import id.kalupi.model.Money
import id.kalupi.model.SignRules
import id.kalupi.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DayGroup(val date: LocalDate, val total: Money, val rows: List<Transaction>)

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

    private val rows = mutableListOf<Transaction>()
    private var cursor: TransactionCursor? = null

    fun refresh() {
        rows.clear()
        cursor = null
        _state.value = ActivityUiState(hasMore = true)
        loadMore()
    }

    fun retry() {
        _state.value = _state.value.copy(error = null)
        loadMore()
    }

    fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.error != null || !current.hasMore) {
            return
        }
        _state.value = current.copy(isLoading = true)
        scope.launch {
            try {
                val page = transactionRepository.page(cursor, pageSize)
                rows += page
                cursor = page.lastOrNull()?.let { TransactionCursor(it.date, it.createdAt, it.id) }
                _state.value = ActivityUiState(
                    groups = group(rows),
                    hasMore = page.size == pageSize,
                    isLoading = false,
                )
            } catch (e: Exception) {
                // A failed page must not leave the list stuck on "Loading…".
                _state.value = _state.value.copy(isLoading = false, error = e.message ?: e.toString())
            }
        }
    }

    fun close() {
        scope.cancel()
    }

    // Rows arrive newest first, so a LinkedHashMap keeps the day order.
    private fun group(rows: List<Transaction>): List<DayGroup> {
        val byDay = LinkedHashMap<LocalDate, MutableList<Transaction>>()
        rows.forEach { byDay.getOrPut(it.date) { mutableListOf() } += it }
        return byDay.map { (date, dayRows) ->
            DayGroup(
                date = date,
                total = dayRows.fold(Money.ZERO) { acc, tx -> acc + tx.amount * SignRules.direction(tx.kind) },
                rows = dayRows,
            )
        }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
