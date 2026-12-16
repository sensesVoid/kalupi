package id.kalupi.domain.ledger

import id.kalupi.model.Account
import id.kalupi.model.Money
import id.kalupi.model.SignRules
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind

object Ledger {

    // Takes the account, not its type, so a caller cannot fold another account's rows in.
    fun balance(account: Account, transactions: List<Transaction>): Money =
        transactions.filter { it.accountId == account.id }.fold(account.openingBalance) { balance, tx ->
            balance + SignRules.delta(account.type, tx.kind, tx.amount)
        }

    // null means no envelope effect, distinct from a zero effect. Every kind is listed so a
    // new kind cannot slip into an else and silently reach an envelope.
    fun envelopeDelta(tx: Transaction): Money? = when (tx.kind) {
        TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS,
        TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN -> null
        TransactionKind.EXPENSE, TransactionKind.DEBT_PAYMENT,
        TransactionKind.ADJUSTMENT_DECREASE -> -tx.amount
        TransactionKind.REFUND, TransactionKind.ADJUSTMENT_INCREASE -> tx.amount
    }

    fun affectsReadyToAssign(tx: Transaction): Money = when (tx.kind) {
        TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS -> tx.amount
        TransactionKind.EXPENSE, TransactionKind.REFUND, TransactionKind.TRANSFER_OUT,
        TransactionKind.TRANSFER_IN, TransactionKind.DEBT_PAYMENT,
        TransactionKind.ADJUSTMENT_INCREASE, TransactionKind.ADJUSTMENT_DECREASE -> Money.ZERO
    }
}
