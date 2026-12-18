package id.kalupi.domain.envelope

import id.kalupi.model.Allocation
import id.kalupi.model.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class MoveTest {

    private val engine = EnvelopeEngine
    private val p1 = "2026-12-01"
    private val p2 = "2026-12-16"

    private fun assigned(categoryId: String, allocations: List<Allocation>): Money {
        return allocations.single { it.categoryId == categoryId }.assigned
    }

    @Test fun `a move shifts the amount from one envelope to another`() {
        val allocs = engine.assign(emptyList(), "food", Money.ofPesos(500), p1, openPeriod = p1)
        val moved = engine.move(allocs, "food", "rent", Money.ofPesos(300), p1, openPeriod = p1)
        assertEquals(Money.ofPesos(200), assigned("food", moved))
        assertEquals(Money.ofPesos(300), assigned("rent", moved))
    }

    @Test fun `a move may overdraw its source, like an assign may`() {
        val moved = engine.move(emptyList(), "food", "rent", Money.ofPesos(100), p1, openPeriod = p1)
        assertEquals(Money.ofPesos(-100), assigned("food", moved))
    }

    @Test fun `a move rejects a closed period, a zero amount and the same envelope`() {
        assertThrows(IllegalArgumentException::class.java) {
            engine.move(emptyList(), "a", "b", Money.ofPesos(1), p2, openPeriod = p1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            engine.move(emptyList(), "a", "b", Money.ZERO, p1, openPeriod = p1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            engine.move(emptyList(), "a", "a", Money.ofPesos(1), p1, openPeriod = p1)
        }
    }
}
