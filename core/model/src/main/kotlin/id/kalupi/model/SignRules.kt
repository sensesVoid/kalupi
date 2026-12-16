package id.kalupi.model

object SignRules {

    fun direction(kind: TransactionKind): Int = when (kind) {
        TransactionKind.EXPENSE, TransactionKind.TRANSFER_OUT,
        TransactionKind.DEBT_PAYMENT, TransactionKind.ADJUSTMENT_DECREASE -> -1
        TransactionKind.INCOME, TransactionKind.REFUND, TransactionKind.TRANSFER_IN,
        TransactionKind.LOAN_PROCEEDS, TransactionKind.ADJUSTMENT_INCREASE -> 1
    }

    // Polarity comes from kind alone: an expense drives a credit-line balance negative.
    // The type is used only to fail closed, so a posting path that forgets validate cannot
    // write a number for a combination the model does not allow.
    fun delta(accountType: AccountType, kind: TransactionKind, amount: Money): Money {
        require(validate(accountType, kind).isSuccess) { "$kind is not valid on ${accountType.name}" }
        return amount * direction(kind)
    }

    fun validate(accountType: AccountType, kind: TransactionKind): Result<Unit> {
        if (accountType.isCreditLine && kind in CREDIT_LINE_REJECTED) {
            return Result.failure(IllegalArgumentException("$kind is not valid on a credit line"))
        }
        return Result.success(Unit)
    }

    private val CREDIT_LINE_REJECTED = setOf(
        TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS, TransactionKind.DEBT_PAYMENT
    )
}
