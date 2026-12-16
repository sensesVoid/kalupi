package id.kalupi.model

import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class EntitiesTest {

    @Test fun `a period is keyed by its start date`() {
        val period = BudgetPeriod(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 31), index = 0)
        assertEquals("2026-12-16", period.id)
        assertEquals(null, period.closedAt)
    }

    @Test fun `a period may not end before it starts`() {
        assertThrows(IllegalArgumentException::class.java) {
            BudgetPeriod(LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 16), index = 0)
        }
        BudgetPeriod(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), index = 0)
    }

    @Test fun `transaction amount must be positive`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofCentavos(-100), categoryId = "c1")
        }
    }

    @Test fun `transfer requires a group id`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.TRANSFER_OUT, transferGroupId = null)
        }
    }

    @Test fun `non-transfer must not carry a group id`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.EXPENSE, categoryId = "c1", transferGroupId = "g1")
        }
    }

    @Test fun `envelope kinds require a category`() {
        val envelopeKinds = listOf(
            TransactionKind.EXPENSE,
            TransactionKind.REFUND,
            TransactionKind.DEBT_PAYMENT,
            TransactionKind.ADJUSTMENT_INCREASE,
            TransactionKind.ADJUSTMENT_DECREASE,
        )
        envelopeKinds.forEach { kind ->
            assertThrows(IllegalArgumentException::class.java) {
                aTransaction(kind = kind, categoryId = null)
            }
            aTransaction(kind = kind, categoryId = "c1")
        }
    }

    @Test fun `non-envelope kinds require no category`() {
        listOf(TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS).forEach { kind ->
            assertThrows(IllegalArgumentException::class.java) {
                aTransaction(kind = kind, categoryId = "c1")
            }
            aTransaction(kind = kind, categoryId = null)
        }
        listOf(TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN).forEach { kind ->
            assertThrows(IllegalArgumentException::class.java) {
                aTransaction(kind = kind, categoryId = "c1", transferGroupId = "g1")
            }
            aTransaction(kind = kind, categoryId = null, transferGroupId = "g1")
        }
    }

    @Test fun `a goal category requires a target and a date`() {
        assertThrows(IllegalArgumentException::class.java) {
            aCategory(envelopeType = EnvelopeType.GOAL, goalTarget = null, goalDate = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            aCategory(envelopeType = EnvelopeType.GOAL, goalTarget = null, goalDate = LocalDate.of(2027, 1, 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            aCategory(envelopeType = EnvelopeType.GOAL, goalTarget = Money.ofPesos(5000), goalDate = null)
        }
    }

    @Test fun `a zero amount is rejected, not only a negative one`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ZERO, categoryId = "c1")
        }
    }

    @Test fun `both transfer legs require a group id`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.TRANSFER_IN, transferGroupId = null)
        }
    }

    @Test fun `credit line account must reference its debt terms`() {
        assertThrows(IllegalArgumentException::class.java) {
            anAccount(type = AccountType.CREDIT_LINE, debtId = null)
        }
    }

    @Test fun `semi monthly schedule requires both anchors in range`() {
        assertThrows(IllegalArgumentException::class.java) {
            aPaySchedule(PayFrequency.SEMI_MONTHLY, anchorDay1 = 15, anchorDay2 = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            aPaySchedule(PayFrequency.SEMI_MONTHLY, anchorDay1 = 0, anchorDay2 = 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            aPaySchedule(PayFrequency.SEMI_MONTHLY, anchorDay1 = 15, anchorDay2 = 32)
        }
        aPaySchedule(PayFrequency.SEMI_MONTHLY, anchorDay1 = 15, anchorDay2 = 30)
    }

    @Test fun `monthly schedule requires its anchor in range`() {
        assertThrows(IllegalArgumentException::class.java) {
            aPaySchedule(PayFrequency.MONTHLY, anchorDay1 = 0, anchorDay2 = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            aPaySchedule(PayFrequency.MONTHLY, anchorDay1 = 32, anchorDay2 = null)
        }
        aPaySchedule(PayFrequency.MONTHLY, anchorDay1 = 15, anchorDay2 = null)
    }

    @Test fun `irregular schedule has no anchor rules`() {
        aPaySchedule(PayFrequency.IRREGULAR, anchorDay1 = 0, anchorDay2 = null)
    }

    private fun aTransaction(
        kind: TransactionKind = TransactionKind.EXPENSE,
        amount: Money = Money.ofCentavos(100),
        categoryId: String? = null,
        transferGroupId: String? = null,
    ): Transaction = Transaction(
        id = "t1",
        accountId = "a1",
        kind = kind,
        amount = amount,
        date = LocalDate.of(2026, 12, 16),
        categoryId = categoryId,
        transferGroupId = transferGroupId,
        payee = "Store",
        note = null,
        createdAt = Instant.parse("2026-12-16T00:00:00Z"),
    )

    private fun aCategory(
        envelopeType: EnvelopeType = EnvelopeType.SPENDABLE,
        goalTarget: Money? = null,
        goalDate: LocalDate? = null,
    ): Category = Category(
        id = "c1",
        name = "Food",
        envelopeType = envelopeType,
        group = "Everyday",
        rolloverEnabled = false,
        archived = false,
        goalTarget = goalTarget,
        goalDate = goalDate,
    )

    private fun aPaySchedule(
        frequency: PayFrequency,
        anchorDay1: Int = 15,
        anchorDay2: Int? = 30,
    ): PaySchedule = PaySchedule(
        id = "s1",
        frequency = frequency,
        anchorDay1 = anchorDay1,
        anchorDay2 = anchorDay2,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    private fun anAccount(
        type: AccountType = AccountType.CASH,
        debtId: String? = null,
    ): Account = Account(
        id = "a1",
        name = "Cash",
        type = type,
        openingBalance = Money.ZERO,
        debtId = debtId,
        archived = false,
    )
}
