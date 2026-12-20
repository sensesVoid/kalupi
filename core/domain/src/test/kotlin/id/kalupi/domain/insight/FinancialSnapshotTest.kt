package id.kalupi.domain.insight

import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.TransactionKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class FinancialSnapshotTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 20)

    @Test fun `income and expense aggregate from the given transactions`() {
        val snapshot = build(
            transactions = listOf(
                line(TransactionKind.INCOME, 1000, LocalDate.of(2026, 11, 5)),
                line(TransactionKind.INCOME, 500, LocalDate.of(2026, 12, 1)),
                line(TransactionKind.EXPENSE, 200, LocalDate.of(2026, 12, 1), "food"),
                line(TransactionKind.EXPENSE, 50, LocalDate.of(2026, 12, 2), "food"),
                line(TransactionKind.TRANSFER_IN, 9999, LocalDate.of(2026, 12, 1)),
                line(TransactionKind.REFUND, 70, LocalDate.of(2026, 12, 1), "food"),
            ),
        )

        assertEquals(Money.ofPesos(1500), snapshot.income)
        assertEquals(Money.ofPesos(250), snapshot.expense)
    }

    @Test fun `spendable sums the envelope balances`() {
        val balances = mapOf("food" to Money.ofPesos(300), "rent" to Money.ofPesos(-100))
        val snapshot = build(envelopeBalances = balances)

        assertEquals(Money.ofPesos(200), snapshot.spendable)
        assertEquals(balances, snapshot.envelopeBalance)
    }

    @Test fun `spendable sums only spendable envelopes while balances carry all envelopes`() {
        val balances = mapOf("food" to Money.ofPesos(300), "rent" to Money.ofPesos(900))
        val snapshot = build(
            envelopeBalances = balances,
            envelopeTypes = mapOf(
                "food" to EnvelopeType.SPENDABLE,
                "rent" to EnvelopeType.RESERVED,
            ),
        )

        assertEquals(Money.ofPesos(300), snapshot.spendable)
        assertEquals(balances, snapshot.envelopeBalance)
    }

    @Test fun `monthly activity is the prior three calendar months plus the current month, oldest first`() {
        val snapshot = build(
            transactions = listOf(
                line(TransactionKind.EXPENSE, 100, LocalDate.of(2026, 10, 1), "food"),
                line(TransactionKind.EXPENSE, 150, LocalDate.of(2026, 10, 31), "food"),
                line(TransactionKind.EXPENSE, 200, LocalDate.of(2026, 11, 15), "food"),
                line(TransactionKind.EXPENSE, 300, LocalDate.of(2026, 12, 20), "food"),
                line(TransactionKind.EXPENSE, 999, LocalDate.of(2026, 9, 30), "food"),
                line(TransactionKind.EXPENSE, 888, LocalDate.of(2026, 8, 31), "food"),
                line(TransactionKind.EXPENSE, 777, LocalDate.of(2027, 1, 1), "food"),
                line(TransactionKind.REFUND, 555, LocalDate.of(2026, 12, 1), "food"),
            ),
            envelopeBalances = mapOf("food" to Money.ofPesos(500), "rent" to Money.ZERO),
            envelopeNames = mapOf("food" to "Food"),
            envelopeTypes = mapOf(
                "food" to EnvelopeType.SPENDABLE,
                "rent" to EnvelopeType.RESERVED,
            ),
        )

        val food = snapshot.envelopes.single { it.envelopeId == "food" }
        assertEquals(
            EnvelopeHistory(
                "food",
                "Food",
                EnvelopeType.SPENDABLE,
                listOf(
                    Money.ofPesos(999),
                    Money.ofPesos(250),
                    Money.ofPesos(200),
                    Money.ofPesos(300),
                ),
            ),
            food,
        )
        val rent = snapshot.envelopes.single { it.envelopeId == "rent" }
        assertEquals("rent", rent.name)
        assertEquals(EnvelopeType.RESERVED, rent.type)
    }

    @Test fun `obligations due before the next payday are summed and later ones are not`() {
        val payday = LocalDate.of(2026, 12, 30)
        val snapshot = build(
            obligations = listOf(
                LocalDate.of(2026, 12, 1) to Money.ofPesos(50),
                LocalDate.of(2026, 12, 20) to Money.ofPesos(100),
                LocalDate.of(2026, 12, 29) to Money.ofPesos(200),
                LocalDate.of(2026, 12, 30) to Money.ofPesos(400),
                LocalDate.of(2027, 1, 5) to Money.ofPesos(800),
            ),
            nextPayday = payday,
        )

        assertEquals(Money.ofPesos(350), snapshot.obligationsBeforeNextPayday)
        assertEquals(payday, snapshot.nextPayday)
    }

    @Test fun `all obligations are summed when next payday is null`() {
        val snapshot = build(
            obligations = listOf(
                LocalDate.of(2026, 12, 20) to Money.ofPesos(100),
                LocalDate.of(2027, 1, 5) to Money.ofPesos(800),
            ),
            nextPayday = null,
        )

        assertEquals(Money.ofPesos(900), snapshot.obligationsBeforeNextPayday)
        assertNull(snapshot.nextPayday)
    }

    @Test fun `trailing daily average is expense over the last 30 days divided by 30`() {
        val snapshot = build(
            transactions = listOf(
                line(TransactionKind.EXPENSE, 300, today, "food"),
                line(TransactionKind.EXPENSE, 302, today.minusDays(29), "food"),
                line(TransactionKind.EXPENSE, 900, today.minusDays(30), "food"),
                line(TransactionKind.EXPENSE, 9000, today.minusDays(40), "food"),
                line(TransactionKind.EXPENSE, 6000, today.plusDays(1), "food"),
                line(TransactionKind.INCOME, 9000, today),
            ),
        )

        // (30000 + 30200) centavos / 30 = 2006.66 centavos, rounded HALF_UP to 2007.
        assertEquals(Money.ofCentavos(2007), snapshot.trailingDailyAverage)
    }

    @Test fun `empty input yields zeros and empty collections`() {
        val snapshot = FinancialSnapshotBuilder.build(
            transactions = emptyList(),
            envelopeBalances = emptyMap(),
            envelopeNames = emptyMap(),
            obligations = emptyList(),
            today = today,
            nextPayday = null,
        )

        assertEquals(Money.ZERO, snapshot.spendable)
        assertEquals(Money.ZERO, snapshot.income)
        assertEquals(Money.ZERO, snapshot.expense)
        assertEquals(Money.ZERO, snapshot.obligationsBeforeNextPayday)
        assertEquals(Money.ZERO, snapshot.trailingDailyAverage)
        assertTrue(snapshot.envelopes.isEmpty())
        assertTrue(snapshot.envelopeBalance.isEmpty())
        assertNull(snapshot.nextPayday)
    }

    @Suppress("LongParameterList")
    private fun build(
        transactions: List<TransactionLine> = emptyList(),
        envelopeBalances: Map<String, Money> = emptyMap(),
        envelopeNames: Map<String, String> = emptyMap(),
        obligations: List<Pair<LocalDate, Money>> = emptyList(),
        nextPayday: LocalDate? = null,
        envelopeTypes: Map<String, EnvelopeType> = emptyMap(),
    ): FinancialSnapshot = FinancialSnapshotBuilder.build(
        transactions = transactions,
        envelopeBalances = envelopeBalances,
        envelopeNames = envelopeNames,
        obligations = obligations,
        today = today,
        nextPayday = nextPayday,
        envelopeTypes = envelopeTypes,
    )

    private fun line(
        kind: TransactionKind,
        pesos: Long,
        date: LocalDate,
        categoryId: String? = null,
    ): TransactionLine = TransactionLine(Money.ofPesos(pesos), kind, date, categoryId)
}
