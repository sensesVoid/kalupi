package id.kalupi.domain.envelope

import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EnvelopeEngineTest {

    private val engine = EnvelopeEngine
    private val p1 = "2026-12-01"
    private val p2 = "2026-12-16"
    private val food = category("food", EnvelopeType.SPENDABLE)
    private val adjustment = category("adjust", EnvelopeType.ADJUSTMENT)

    @Test fun `available is assignments plus activity across all periods`() {
        val allocs = listOf(alloc("food", p1, 500_000), alloc("food", p2, 300_000))
        val txs = listOf(expense("food", 200_000))
        assertEquals(Money.ofCentavos(600_000), engine.available(food, allocs, txs))
    }

    @Test fun `an envelope with spending and no assignment goes negative`() {
        assertEquals(
            Money.ofCentavos(-200_000),
            engine.available(food, emptyList(), listOf(expense("food", 200_000))),
        )
    }

    @Test fun `available ignores other categories and a refund restores the envelope`() {
        val allocs = listOf(alloc("food", p1, 100_000), alloc("bills", p1, 50_000))
        val txs = listOf(
            expense("food", 20_000),
            expense("bills", 99_999),
            refund("food", 5_000),
        )
        assertEquals(Money.ofCentavos(85_000), engine.available(food, allocs, txs))
    }

    @Test fun `assigning beyond ready to assign is allowed and produces a negative remainder`() {
        val allocs = engine.assign(emptyList(), "food", Money.ofPesos(9_000), p1, openPeriod = p1)
        val rta = Money.ofPesos(5_000).minus(engine.totalAvailable(listOf(food), allocs, emptyList()))
        assertTrue(rta.isNegative())
        assertEquals(Money.ofPesos(-4_000), rta)
    }

    @Test fun `assign merges into the existing row for the category and period`() {
        val once = engine.assign(emptyList(), "food", Money.ofPesos(100), p1, openPeriod = p1)
        val twice = engine.assign(once, "food", Money.ofPesos(50), p1, openPeriod = p1)
        assertEquals(1, twice.size)
        assertEquals(Money.ofPesos(150), twice.single().assigned)
    }

    @Test fun `assign rejects a period that is not open`() {
        assertThrows(IllegalArgumentException::class.java) {
            engine.assign(emptyList(), "food", Money.ofPesos(100), periodId = p2, openPeriod = p1)
        }
    }

    @Test fun `safe to spend counts only spendable envelopes`() {
        val cats = listOf(category("food", EnvelopeType.SPENDABLE), category("bills", EnvelopeType.RESERVED))
        val allocs = listOf(alloc("food", p1, 64_000), alloc("bills", p1, 260_000))
        assertEquals(Money.ofCentavos(64_000), engine.safeToSpend(cats, allocs, emptyList()))
    }

    @Test fun `close period sweeps an unspent spendable envelope into the next period as a negative assignment`() {
        val allocs = listOf(alloc("food", p1, 100_000))
        val txs = listOf(expense("food", 60_000))
        val next = engine.closePeriod(listOf(food), allocs, txs, nextPeriodId = p2)
        val p2Row = next.single { it.categoryId == "food" && it.periodId == p2 }
        assertEquals(Money.ofCentavos(-40_000), p2Row.assigned)
    }

    @Test fun `a sweep zeroes the envelope and raises derived ready to assign by the swept amount`() {
        val cashable = Money.ofPesos(5_000)
        val allocs = listOf(alloc("food", p1, 100_000))
        val txs = listOf(expense("food", 60_000))
        val rtaBefore = cashable - engine.totalAvailable(listOf(food), allocs, txs)
        val next = engine.closePeriod(listOf(food), allocs, txs, nextPeriodId = p2)
        val rtaAfter = cashable - engine.totalAvailable(listOf(food), next, txs)
        assertEquals(Money.ZERO, engine.available(food, next, txs))
        assertEquals(rtaBefore + Money.ofCentavos(40_000), rtaAfter)
    }

    @Test fun `closing an already swept period adds no second sweep`() {
        val allocs = listOf(alloc("food", p1, 100_000))
        val txs = listOf(expense("food", 60_000))
        val once = engine.closePeriod(listOf(food), allocs, txs, nextPeriodId = p2)
        val twice = engine.closePeriod(listOf(food), once, txs, nextPeriodId = p2)
        assertEquals(Money.ofCentavos(-40_000), twice.single { it.categoryId == "food" && it.periodId == p2 }.assigned)
        assertEquals(once.size, twice.size)
    }

    @Test fun `a negative envelope carries forward without sweeping`() {
        val allocs = listOf(alloc("food", p1, 50_000))
        val txs = listOf(expense("food", 90_000))
        val next = engine.closePeriod(listOf(food), allocs, txs, nextPeriodId = p2)
        assertTrue(next.none { it.periodId == p2 && it.categoryId == "food" })
    }

    @Test fun `a zero spendable balance adds no sweep row`() {
        val allocs = listOf(alloc("food", p1, 60_000))
        val txs = listOf(expense("food", 60_000))
        val next = engine.closePeriod(listOf(food), allocs, txs, nextPeriodId = p2)
        assertTrue(next.none { it.periodId == p2 && it.categoryId == "food" })
    }

    @Test fun `a spendable envelope with rollover enabled keeps its positive balance at close`() {
        val rolling = category("food", EnvelopeType.SPENDABLE, rolloverEnabled = true)
        val allocs = listOf(alloc("food", p1, 100_000))
        val txs = listOf(expense("food", 60_000))
        val next = engine.closePeriod(listOf(rolling), allocs, txs, nextPeriodId = p2)
        assertTrue(next.none { it.periodId == p2 && it.categoryId == "food" })
        assertEquals(Money.ofCentavos(40_000), engine.available(rolling, next, txs))
    }

    @Test fun `reserved goal and debt service envelopes carry positive balances forward`() {
        val cats = listOf(
            category("bills", EnvelopeType.RESERVED),
            category("savings", EnvelopeType.GOAL),
            category("loan", EnvelopeType.DEBT_SERVICE),
        )
        val allocs = cats.map { alloc(it.id, p1, 10_000) }
        val next = engine.closePeriod(cats, allocs, emptyList(), nextPeriodId = p2)
        assertTrue(next.none { it.periodId == p2 }, "no envelope of these types may sweep: $next")
    }

    @Test fun `a positive adjustment envelope returns to ready to assign at close`() {
        val allocs = listOf(alloc("adjust", p1, 30_000))
        val next = engine.closePeriod(listOf(adjustment), allocs, emptyList(), nextPeriodId = p2)
        assertEquals(Money.ofCentavos(-30_000), next.single { it.periodId == p2 }.assigned)
    }

    @Test fun `a negative adjustment envelope carries forward without sweeping`() {
        val allocs = listOf(alloc("adjust", p1, 10_000))
        val txs = listOf(expense("adjust", 25_000))
        val next = engine.closePeriod(listOf(adjustment), allocs, txs, nextPeriodId = p2)
        assertTrue(next.none { it.periodId == p2 && it.categoryId == "adjust" })
    }

    private fun category(
        id: String,
        type: EnvelopeType,
        rolloverEnabled: Boolean = false,
    ): Category = Category(
        id = id,
        name = id,
        envelopeType = type,
        group = "test",
        rolloverEnabled = rolloverEnabled,
        archived = false,
        goalTarget = if (type == EnvelopeType.GOAL) Money.ofPesos(1_000) else null,
        goalDate = if (type == EnvelopeType.GOAL) LocalDate.of(2027, 1, 1) else null,
    )

    private fun alloc(categoryId: String, periodId: String, centavos: Long): Allocation =
        Allocation(categoryId = categoryId, periodId = periodId, assigned = Money.ofCentavos(centavos))

    private fun expense(categoryId: String, centavos: Long): Transaction =
        aTransaction(TransactionKind.EXPENSE, categoryId, centavos)

    private fun refund(categoryId: String, centavos: Long): Transaction =
        aTransaction(TransactionKind.REFUND, categoryId, centavos)

    private fun aTransaction(kind: TransactionKind, categoryId: String, centavos: Long): Transaction = Transaction(
        id = "tx-$kind-$categoryId-$centavos",
        accountId = "a1",
        kind = kind,
        amount = Money.ofCentavos(centavos),
        date = LocalDate.of(2026, 12, 10),
        categoryId = categoryId,
        transferGroupId = null,
        payee = "Store",
        note = null,
        createdAt = Instant.parse("2026-12-16T00:00:00Z"),
    )
}
