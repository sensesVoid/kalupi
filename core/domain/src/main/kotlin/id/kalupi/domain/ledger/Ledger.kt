package id.kalupi.domain.ledger

import id.kalupi.model.AccountType
import id.kalupi.model.Money
import id.kalupi.model.SignRules
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind

object Ledger {

    fun balance(opening: Money, transactions: List<Transaction>, accountType: AccountType): Money =
        transactions.fold(opening) { balance, tx ->
            balance + SignRules.delta(accountType, tx.kind, tx.amount)
        }

    // null means no envelope effect, distinct from a zero effect.
    fun envelopeDelta(tx: Transaction): Money? = when (tx.kind) {
        TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS,
        TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN -> null
        else -> tx.amount * SignRules.direction(tx.kind)
    }

    fun affectsReadyToAssign(tx: Transaction): Money = when (tx.kind) {
        TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS -> tx.amount
        else -> Money.ZERO
    }
}
