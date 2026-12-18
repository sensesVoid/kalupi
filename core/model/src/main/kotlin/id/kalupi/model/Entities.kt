package id.kalupi.model

import java.time.Instant
import java.time.LocalDate

enum class EnvelopeType {
    SPENDABLE, RESERVED, GOAL, DEBT_SERVICE, ADJUSTMENT
}

enum class PayFrequency {
    SEMI_MONTHLY, MONTHLY, BIWEEKLY, WEEKLY, IRREGULAR
}

// openingBalance is the only balance an account stores; the live balance is derived from transactions.
data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val openingBalance: Money,
    val debtId: String?,
    val archived: Boolean,
) {
    init {
        require(!type.isCreditLine || debtId != null) { "credit line account must reference its debt terms" }
    }
}

data class Transaction(
    val id: String,
    val accountId: String,
    val kind: TransactionKind,
    val amount: Money,
    val date: LocalDate,
    val categoryId: String?,
    val transferGroupId: String?,
    val payee: String,
    val note: String?,
    val createdAt: Instant,
) {
    init {
        require(amount > Money.ZERO) { "transaction amount must be positive" }
        val isTransfer = kind == TransactionKind.TRANSFER_OUT || kind == TransactionKind.TRANSFER_IN
        require(!isTransfer || transferGroupId != null) { "transfer requires a group id" }
        require(isTransfer || transferGroupId == null) { "non-transfer must not carry a group id" }
        val touchesEnvelope = when (kind) {
            TransactionKind.EXPENSE, TransactionKind.REFUND, TransactionKind.DEBT_PAYMENT,
            TransactionKind.ADJUSTMENT_INCREASE, TransactionKind.ADJUSTMENT_DECREASE -> true
            TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS,
            TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN -> false
        }
        require(!touchesEnvelope || categoryId != null) { "$kind requires a category" }
        require(touchesEnvelope || categoryId == null) { "$kind must not carry a category" }
    }
}

data class Category(
    val id: String,
    val name: String,
    val envelopeType: EnvelopeType,
    val group: String,
    val rolloverEnabled: Boolean,
    val archived: Boolean,
    val goalTarget: Money?,
    val goalDate: LocalDate?,
) {
    init {
        require(envelopeType != EnvelopeType.GOAL || (goalTarget != null && goalDate != null)) {
            "a goal category requires a target and a date"
        }
    }
}

data class PaySchedule(
    val id: String,
    val frequency: PayFrequency,
    val anchorDay1: Int,
    val anchorDay2: Int?,
    val effectiveFrom: LocalDate,
) {
    init {
        when (frequency) {
            PayFrequency.SEMI_MONTHLY -> {
                require(anchorDay1 in 1..MAX_ANCHOR_DAY) { "anchor day must be between 1 and 31" }
                val day2 = requireNotNull(anchorDay2) { "semi-monthly schedule requires anchorDay2" }
                require(day2 in 1..MAX_ANCHOR_DAY) { "anchor day must be between 1 and 31" }
            }
            PayFrequency.MONTHLY -> require(anchorDay1 in 1..MAX_ANCHOR_DAY) {
                "anchor day must be between 1 and 31"
            }
            // Weekly/biweekly anchor on effectiveFrom; irregular has no anchor at all.
            PayFrequency.WEEKLY, PayFrequency.BIWEEKLY, PayFrequency.IRREGULAR -> Unit
        }
    }

    private companion object {
        const val MAX_ANCHOR_DAY: Int = 31
    }
}

// id is the start date: periods are naturally keyed, so an Allocation can reference one
// without anything having to mint and thread an id through pure functions.
data class BudgetPeriod(
    val start: LocalDate,
    val end: LocalDate,
    val index: Int,
    val closedAt: Instant? = null,
) {
    val id: String get() = start.toString()

    init {
        require(!end.isBefore(start)) { "period must not end before it starts" }
    }
}

data class Allocation(
    val categoryId: String,
    val periodId: String,
    val assigned: Money,
)

// annualRate is basis points (2999 = 29.99%), never a percentage decimal. A credit line's
// balance derives from its linked account; a term loan is the debt itself, with no account.
data class Debt(
    val id: String,
    val name: String,
    val isCreditLine: Boolean,
    val openingBalance: Money?,
    val annualRate: Int?,
    val termPeriods: Int?,
    val fixedPayment: Money?,
    val minimumPayment: Money?,
    val dueDay: Int?,
) {
    init {
        if (isCreditLine) {
            require(openingBalance == null) { "a credit line has no opening balance" }
            require(minimumPayment != null) { "a credit line requires a minimum payment" }
        } else {
            require(openingBalance != null) { "a term loan requires an opening balance" }
            require(termPeriods != null) { "a term loan requires a term in periods" }
            require(fixedPayment != null) { "a term loan requires a fixed payment" }
        }
        val day = requireNotNull(dueDay) { "a debt requires a due day" }
        require(day in 1..MAX_DUE_DAY) { "due day must be between 1 and 31" }
    }

    private companion object {
        const val MAX_DUE_DAY: Int = 31
    }
}

// Reporting only: principal and interest split the payment, neither touches the invariant.
data class DebtPayment(
    val id: String,
    val debtId: String,
    val amount: Money,
    val principal: Money,
    val interest: Money,
    val date: LocalDate,
    val transactionId: String,
) {
    init {
        require(principal + interest == amount) { "principal plus interest must equal the amount" }
    }
}
