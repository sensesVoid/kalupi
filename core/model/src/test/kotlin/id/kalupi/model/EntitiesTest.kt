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

    @Test fun `transaction amount must be positive`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofCentavos(-100))
        }
    }

    @Test fun `transfer requires a group id`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.TRANSFER_OUT, transferGroupId = null)
        }
    }

    @Test fun `non-transfer must not carry a group id`() {
        assertThrows(IllegalArgumentException::class.java) {
            aTransaction(kind = TransactionKind.EXPENSE, transferGroupId = "g1")
        }
    }

    @Test fun `a goal category requires a target and a date`() {
        assertThrows(IllegalArgumentException::class.java) {
            aCategory(envelopeType = EnvelopeType.GOAL, goalTarget = null, goalDate = null)
        }
    }

    @Test fun `credit line account must reference its debt terms`() {
        assertThrows(IllegalArgumentException::class.java) {
            anAccount(type = AccountType.CREDIT_LINE, debtId = null)
        }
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
