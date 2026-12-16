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
)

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
