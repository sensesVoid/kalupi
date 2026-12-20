package id.kalupi.transactions

import id.kalupi.data.AccountRepository
import id.kalupi.data.QuarantineRepository
import id.kalupi.model.Account
import id.kalupi.model.QuarantineCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QuarantineRow(
    val candidate: QuarantineCandidate,
    val learnedCategoryId: String?,
)

data class QuarantineUiState(
    val rows: List<QuarantineRow> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val error: String? = null,
)

class QuarantineViewModel(
    private val quarantineRepository: QuarantineRepository,
    private val accountRepository: AccountRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(QuarantineUiState())
    val state: StateFlow<QuarantineUiState> = _state.asStateFlow()

    init {
        scope.launch {
            try {
                accountRepository.observeAccounts().collect { accounts ->
                    _state.update { it.copy(accounts = accounts) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: e.toString()) }
            }
        }
        scope.launch {
            try {
                quarantineRepository.observePending().collect { candidates ->
                    val rows = candidates.map { candidate ->
                        QuarantineRow(
                            candidate = candidate,
                            learnedCategoryId = quarantineRepository.learnedCategoryFor(candidate.merchant),
                        )
                    }
                    // Keep any confirm error: a rolled-back confirm can re-emit the same rows.
                    _state.update { it.copy(rows = rows) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: e.toString()) }
            }
        }
    }

    fun confirm(id: String, categoryId: String?, accountId: String) {
        scope.launch {
            try {
                val confirmed = quarantineRepository.confirm(id, categoryId, accountId)
                _state.update {
                    it.copy(error = if (confirmed) null else "This notification is no longer pending")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The repository transaction rolled back, so the row stays pending.
                _state.update { it.copy(error = e.message ?: e.toString()) }
            }
        }
    }

    fun ignore(id: String) {
        scope.launch {
            try {
                quarantineRepository.ignore(id)
                _state.update { it.copy(error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: e.toString()) }
            }
        }
    }

    fun close() {
        scope.cancel()
    }
}
