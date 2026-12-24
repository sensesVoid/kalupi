package id.kalupi.settings

import id.kalupi.data.AccountRepository
import id.kalupi.data.BudgetRepository
import id.kalupi.data.ImportCandidate
import id.kalupi.data.ImportRepository
import id.kalupi.domain.importing.Csv
import id.kalupi.domain.importing.DateFormat
import id.kalupi.domain.importing.ImportMapping
import id.kalupi.domain.importing.SignRule
import id.kalupi.model.Account
import id.kalupi.model.Category
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportUiState(
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val dateColumn: Int = 0,
    val amountColumn: Int = 1,
    val descriptionColumn: Int? = null,
    val dateFormat: DateFormat = DateFormat.ISO,
    val signRule: SignRule = SignRule.AS_IS,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val accountId: String? = null,
    val categoryId: String? = null,
    val candidates: List<ImportCandidate> = emptyList(),
    val lastBatchId: String? = null,
    val message: String? = null,
    val isBusy: Boolean = false,
) {
    val importable: List<ImportCandidate>
        get() = candidates.filterNot { it.isDuplicate }
}

class ImportViewModel(
    private val importRepository: ImportRepository,
    private val accountRepository: AccountRepository,
    private val budgetRepository: BudgetRepository,
    private val now: () -> Instant = { Instant.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    init {
        scope.launch {
            runCatching {
                val accounts = accountRepository.accounts()
                val categories = budgetRepository.observeCategories().first()
                _state.update {
                    it.copy(
                        accounts = accounts,
                        categories = categories,
                        accountId = accounts.firstOrNull()?.id,
                    )
                }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                _state.update {
                    it.copy(message = "Could not load accounts: ${e.message}. Close and reopen Import, then try again.")
                }
            }
        }
    }

    fun close() {
        scope.cancel()
    }

    // Row 0 is the header (a CSV export always has one), the rest are data.
    fun loadCsv(text: String) {
        val parsed = Csv.parse(text)
        val header = parsed.firstOrNull().orEmpty()
        _state.update {
            it.copy(
                headers = header,
                rows = parsed.drop(1),
                dateColumn = 0,
                amountColumn = 1,
                descriptionColumn = if (header.size > 2) 2 else null,
                candidates = emptyList(),
                message = null,
            )
        }
    }

    fun setDateColumn(column: Int) = updateMapping { it.copy(dateColumn = column) }

    fun setAmountColumn(column: Int) = updateMapping { it.copy(amountColumn = column) }

    fun setDescriptionColumn(column: Int?) = updateMapping { it.copy(descriptionColumn = column) }

    fun setDateFormat(format: DateFormat) = updateMapping { it.copy(dateFormat = format) }

    fun setSignRule(rule: SignRule) = updateMapping { it.copy(signRule = rule) }

    fun setAccount(id: String?) = updateMapping { it.copy(accountId = id) }

    fun setCategory(id: String?) {
        _state.update { it.copy(categoryId = id) }
    }

    private fun updateMapping(change: (ImportUiState) -> ImportUiState) {
        _state.update(change)
        refreshPreview()
    }

    private fun mapping(state: ImportUiState) = ImportMapping(
        dateColumn = state.dateColumn,
        amountColumn = state.amountColumn,
        descriptionColumn = state.descriptionColumn,
        dateFormat = state.dateFormat,
        signRule = state.signRule,
    )

    fun refreshPreview() {
        val snapshot = _state.value
        val accountId = snapshot.accountId ?: return
        scope.launch {
            try {
                val candidates = importRepository.preview(snapshot.rows, mapping(snapshot), accountId)
                _state.update { it.copy(candidates = candidates) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        message = "Could not preview the file: ${e.message}. " +
                            "Check the date and amount columns, then try again.",
                    )
                }
            }
        }
    }

    fun commit() {
        val snapshot = _state.value
        val accountId = snapshot.accountId ?: return
        if (snapshot.importable.isEmpty()) return
        _state.update { it.copy(isBusy = true, message = null) }
        scope.launch {
            try {
                val batchId = UUID.randomUUID().toString()
                val inserted = importRepository.commit(
                    batchId = batchId,
                    candidates = snapshot.candidates,
                    accountId = accountId,
                    categoryId = snapshot.categoryId,
                    now = now(),
                )
                _state.update {
                    it.copy(lastBatchId = batchId, isBusy = false, message = "$inserted transactions imported")
                }
                refreshPreview()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(isBusy = false, message = "Import failed: ${e.message}. Check the mapping, then try again.")
                }
            }
        }
    }

    fun reverseLast() {
        val batchId = _state.value.lastBatchId ?: return
        _state.update { it.copy(isBusy = true, message = null) }
        scope.launch {
            try {
                val reversed = importRepository.reverse(batchId)
                _state.update {
                    it.copy(lastBatchId = null, isBusy = false, message = "$reversed transactions undone")
                }
                refreshPreview()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false, message = "Undo failed: ${e.message}. Try again.") }
            }
        }
    }
}
