package id.kalupi.debts

import id.kalupi.data.AccountRepository
import id.kalupi.data.DebtRepository
import id.kalupi.domain.debt.DebtProjection
import id.kalupi.domain.debt.DebtProjector
import id.kalupi.model.AccountType
import id.kalupi.model.Debt
import id.kalupi.model.Money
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

data class DebtsUiState(
    val creditLines: List<CreditLineRow> = emptyList(),
    val termLoans: List<TermLoanRow> = emptyList(),
)

// debt stays null until terms exist: Settings can create a card account without a Debt row.
data class CreditLineRow(
    val accountId: String,
    val accountName: String,
    val debtId: String,
    val debt: Debt?,
    val balance: Money,
    val projection: DebtProjection?,
) {
    val needsTerms: Boolean
        get() = debt == null || debt.annualRate == null || debt.minimumPayment == null
}

data class TermLoanRow(
    val debt: Debt,
    val balance: Money,
    val projection: DebtProjection?,
)

class DebtsViewModel(
    private val debtRepository: DebtRepository,
    private val accountRepository: AccountRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(DebtsUiState())
    val state: StateFlow<DebtsUiState> = _state.asStateFlow()

    init {
        scope.launch {
            combine(
                accountRepository.observeAccounts(),
                accountRepository.observeBalances(),
                debtRepository.observeDebts(),
            ) { accounts, balances, debts ->
                val creditLines = accounts
                    .filter { it.type == AccountType.CREDIT_LINE }
                    .map { account ->
                        val debtId = checkNotNull(account.debtId) // the Account invariant guarantees it
                        val debt = debts.firstOrNull { it.id == debtId }
                        val balance = balances[account.id] ?: Money.ZERO
                        // The balance is signed: a card that owes is negative, and the
                        // projection is about the amount owed.
                        val owed = if (balance.isNegative()) -balance else balance
                        val projection = debt?.let { d ->
                            val rate = d.annualRate
                            val minimum = d.minimumPayment
                            if (rate != null && minimum != null) {
                                DebtProjector.project(owed, rate, minimum)
                            } else {
                                null
                            }
                        }
                        CreditLineRow(account.id, account.name, debtId, debt, balance, projection)
                    }
                val termLoans = debts.filterNot { it.isCreditLine }.map { debt ->
                    val balance = debt.openingBalance ?: Money.ZERO
                    val projection = debt.annualRate?.let { rate ->
                        debt.fixedPayment?.let { payment -> DebtProjector.project(balance, rate, payment) }
                    }
                    TermLoanRow(debt, balance, projection)
                }
                DebtsUiState(creditLines, termLoans)
            }.flowOn(Dispatchers.Default)
                .collect { _state.value = it }
        }
    }

    suspend fun addOrUpdate(debt: Debt) {
        debtRepository.add(debt)
    }

    fun close() {
        scope.cancel()
    }
}
