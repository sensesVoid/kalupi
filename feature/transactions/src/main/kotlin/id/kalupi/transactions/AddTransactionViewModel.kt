package id.kalupi.transactions

import id.kalupi.data.AccountRepository
import id.kalupi.data.BudgetRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.model.Account
import id.kalupi.model.Category
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AddAction { EXPENSE, INCOME, TRANSFER }

data class AddSheetState(
    val action: AddAction = AddAction.EXPENSE,
    val amountText: String = "",
    val categoryId: String? = null,
    val accountId: String? = null,
    val toAccountId: String? = null,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    val noteVisible: Boolean = false,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val isSaving: Boolean = false,
    val isEditing: Boolean = false,
    val isTransferLocked: Boolean = false,
) {
    val amount: Money?
        get() = amountText.takeIf { it.isNotBlank() }?.let { runCatching { Money.parse(it) }.getOrNull() }

    // R13: only EXPENSE carries a category; INCOME must save with categoryId = null.
    val canSave: Boolean
        get() {
            if (isSaving || isTransferLocked) return false
            val parsed = amount
            if (parsed == null || parsed <= Money.ZERO || accountId == null) return false
            return when (action) {
                AddAction.EXPENSE -> categoryId != null
                AddAction.INCOME -> true
                AddAction.TRANSFER -> toAccountId != null && toAccountId != accountId
            }
        }
}

class AddTransactionViewModel(
    private val accountRepository: AccountRepository,
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val today: () -> LocalDate,
    private val now: () -> Instant,
    private val initial: Transaction? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(initialState(initial))
    val state: StateFlow<AddSheetState> = _state.asStateFlow()

    // Knowledge-cross UI only: transfer rows open read-only (the repository refuses transfer edits).
    private fun initialState(initial: Transaction?): AddSheetState {
        if (initial == null) return AddSheetState(date = today())
        val locked = initial.kind == TransactionKind.TRANSFER_OUT || initial.kind == TransactionKind.TRANSFER_IN
        return AddSheetState(
            action = when (initial.kind) {
                TransactionKind.INCOME -> AddAction.INCOME
                TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN -> AddAction.TRANSFER
                else -> AddAction.EXPENSE
            },
            amountText = MoneyFormatter.format(initial.amount),
            categoryId = initial.categoryId,
            accountId = initial.accountId,
            toAccountId = null,
            date = initial.date,
            note = initial.note.orEmpty(),
            noteVisible = initial.note != null,
            isEditing = true,
            isTransferLocked = locked,
        )
    }

    init {
        scope.launch {
            val accounts = accountRepository.observeAccounts().first()
            val categories = budgetRepository.observeCategories().first()
            val latestAccountId = transactionRepository.latestAccountId()
            _state.update { current ->
                // Keep an account the user already picked; otherwise last used, else first.
                val defaultAccountId = current.accountId
                    ?: latestAccountId?.takeIf { id -> accounts.any { it.id == id } }
                    ?: accounts.firstOrNull()?.id
                current.copy(accounts = accounts, categories = categories, accountId = defaultAccountId)
            }
        }
    }

    fun setAction(action: AddAction) {
        _state.update {
            it.copy(action = action, categoryId = if (action == AddAction.EXPENSE) it.categoryId else null)
        }
    }

    fun setAmount(text: String) {
        _state.update { it.copy(amountText = text) }
    }

    fun setCategory(categoryId: String?) {
        _state.update { it.copy(categoryId = categoryId) }
    }

    fun setAccount(accountId: String) {
        _state.update { it.copy(accountId = accountId) }
    }

    fun setToAccount(accountId: String) {
        _state.update { it.copy(toAccountId = accountId) }
    }

    fun setDate(date: LocalDate) {
        _state.update { it.copy(date = date) }
    }

    fun setNote(note: String) {
        _state.update { it.copy(note = note) }
    }

    fun revealNote() {
        _state.update { it.copy(noteVisible = true) }
    }

    fun close() {
        scope.cancel()
    }

    // Repository exceptions are not caught: the sheet surfaces them, a bad pairing stays loud.
    suspend fun save(): Result<Unit> {
        // getAndUpdate is the atomic claim: a second tap while a save is in flight cannot insert.
        val current = _state.getAndUpdate { state ->
            if (!state.canSave || state.isSaving) state else state.copy(isSaving = true)
        }
        if (current.isSaving) {
            return Result.failure(IllegalStateException("A save is already in progress"))
        }
        require(current.canSave) { "Cannot save transaction yet" }
        try {
            val amount = requireNotNull(current.amount)
            val accountId = requireNotNull(current.accountId)
            val note = current.note.ifBlank { null }
            val createdAt = now()
            val editing = initial
            if (editing != null) {
                // Identity is immutable on edit; kind follows the sheet's action.
                transactionRepository.update(
                    editing.copy(
                        accountId = accountId,
                        kind = when (current.action) {
                            AddAction.EXPENSE -> TransactionKind.EXPENSE
                            AddAction.INCOME -> TransactionKind.INCOME
                            // Unreachable: canSave is false while a transfer row is locked.
                            AddAction.TRANSFER -> editing.kind
                        },
                        amount = amount,
                        date = current.date,
                        categoryId = if (current.action == AddAction.EXPENSE) current.categoryId else null,
                        note = note,
                    ),
                )
                return Result.success(Unit)
            }
            when (current.action) {
                AddAction.EXPENSE -> transactionRepository.add(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        accountId = accountId,
                        kind = TransactionKind.EXPENSE,
                        amount = amount,
                        date = current.date,
                        categoryId = current.categoryId,
                        transferGroupId = null,
                        payee = "",
                        note = note,
                        createdAt = createdAt,
                    ),
                )
                AddAction.INCOME -> transactionRepository.add(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        accountId = accountId,
                        kind = TransactionKind.INCOME,
                        amount = amount,
                        date = current.date,
                        categoryId = null,
                        transferGroupId = null,
                        payee = "",
                        note = note,
                        createdAt = createdAt,
                    ),
                )
                AddAction.TRANSFER -> {
                    val toAccountId = requireNotNull(current.toAccountId)
                    val groupId = UUID.randomUUID().toString()
                    transactionRepository.addTransfer(
                        Transaction(
                            id = UUID.randomUUID().toString(),
                            accountId = accountId,
                            kind = TransactionKind.TRANSFER_OUT,
                            amount = amount,
                            date = current.date,
                            categoryId = null,
                            transferGroupId = groupId,
                            payee = "",
                            note = note,
                            createdAt = createdAt,
                        ),
                        Transaction(
                            id = UUID.randomUUID().toString(),
                            accountId = toAccountId,
                            kind = TransactionKind.TRANSFER_IN,
                            amount = amount,
                            date = current.date,
                            categoryId = null,
                            transferGroupId = groupId,
                            payee = "",
                            note = note,
                            createdAt = createdAt,
                        ),
                    )
                }
            }
            return Result.success(Unit)
        } finally {
            _state.update { it.copy(isSaving = false) }
        }
    }
}
