package id.kalupi.model

import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class MarketTest {

    @Test fun `a product keeps its name category and unit`() {
        val product = MarketProduct("p1", "Sinandomeng", "Rice", "kg")
        assertEquals("Sinandomeng", product.name)
        assertEquals("Rice", product.category)
        assertEquals("kg", product.unit)
    }

    @Test fun `every initial category is accepted`() {
        MarketProduct.CATEGORIES.forEach { category ->
            MarketProduct("p1", "Rice", category, "kg")
        }
        assertEquals(
            listOf(
                "Rice", "Meat", "Poultry", "Fish", "Vegetables", "Fruits", "Eggs",
                "Cooking oil", "Sugar", "Milk", "Fuel", "Other",
            ),
            MarketProduct.CATEGORIES,
        )
    }

    @Test fun `a blank product name is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MarketProduct("p1", " ", "Rice", "kg")
        }
    }

    @Test fun `a blank category is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MarketProduct("p1", "Rice", "", "kg")
        }
    }

    @Test fun `a blank unit is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MarketProduct("p1", "Rice", "Rice", " ")
        }
    }

    @Test fun `an unknown category is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MarketProduct("p1", "Rice", "Grains", "kg")
        }
    }

    @Test fun `a price keeps its amount source and observation date`() {
        val observedAt = Instant.parse("2026-12-19T00:00:00Z")
        val price = MarketPrice("p1", Money.ofPesos(55), "Manual", observedAt)
        assertEquals(Money.ofPesos(55), price.centavos)
        assertEquals("Manual", price.source)
        assertEquals(observedAt, price.observedAt)
    }

    @Test fun `a zero price is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MarketPrice("p1", Money.ZERO, "Manual", Instant.parse("2026-12-19T00:00:00Z"))
        }
    }

    @Test fun `a negative price is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MarketPrice("p1", Money.ofCentavos(-100), "Manual", Instant.parse("2026-12-19T00:00:00Z"))
        }
    }
}
