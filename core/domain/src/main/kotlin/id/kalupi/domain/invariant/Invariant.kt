package id.kalupi.domain.invariant

import id.kalupi.domain.envelope.EnvelopeEngine
import id.kalupi.domain.ledger.Ledger
import id.kalupi.model.Account
import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.Money
import id.kalupi.model.Transaction

sealed interface InvariantResult {
    data class Holds(val left: Money, val right: Money) : InvariantResult
    data class Violated(val left: Money, val right: Money, val delta: Money) : InvariantResult
}

object Invariant {

    fun netCashable(accounts: List<Account>, transactions: List<Transaction>): Money =
        accounts.fold(Money.ZERO) { acc, account -> acc + Ledger.balance(account, transactions) }

    fun readyToAssign(
        accounts: List<Account>,
        categories: List<Category>,
        allocations: List<Allocation>,
        transactions: List<Transaction>,
    ): Money = netCashable(accounts, transactions) -
        EnvelopeEngine.totalAvailable(categories, allocations, transactions)

    // Compares against the event-table accumulated remainder, not the derived one (a derived
    // remainder would make this equality hold by construction and prove nothing).
    fun check(
        accounts: List<Account>,
        categories: List<Category>,
        allocations: List<Allocation>,
        transactions: List<Transaction>,
    ): InvariantResult {
        val left = netCashable(accounts, transactions)
        val accumulatedReady = accounts.fold(Money.ZERO) { acc, account -> acc + account.openingBalance } +
            transactions.fold(Money.ZERO) { acc, tx -> acc + Ledger.affectsReadyToAssign(tx) } -
            allocations.fold(Money.ZERO) { acc, allocation -> acc + allocation.assigned }
        val right = EnvelopeEngine.totalAvailable(categories, allocations, transactions) + accumulatedReady
        return if (left == right) {
            InvariantResult.Holds(left, right)
        } else {
            InvariantResult.Violated(left, right, left - right)
        }
    }
}
