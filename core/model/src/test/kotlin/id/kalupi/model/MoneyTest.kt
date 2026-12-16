package id.kalupi.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// Money is Long centavos, so every expectation here is an exact integer count.
class MoneyTest {
    @Test fun `parse strips currency symbol and thousands separators`() {
        assertEquals(124050L, Money.parse("₱1,240.50").centavos)
    }
    @Test fun `parse rejects three decimal places`() {
        assertThrows(IllegalArgumentException::class.java) { Money.parse("1,240.501") }
    }
    @Test fun `parse accepts whole pesos without separator`() {
        assertEquals(50000L, Money.parse("500").centavos)
    }
    @Test fun `addition and subtraction are exact`() {
        assertEquals(Money.ofCentavos(30), Money.ofCentavos(10) + Money.ofCentavos(20))
        assertEquals(Money.ofCentavos(999999999999), Money.ofCentavos(1000000000000) - Money.ofCentavos(1))
    }
    @Test fun `division rounds half up`() {
        assertEquals(Money.ofCentavos(333), Money.ofCentavos(1000).div(3))
        assertEquals(Money.ofCentavos(334), Money.ofCentavos(1001).div(3))
    }
    @Test fun `division rounds a tie away from zero`() {
        assertEquals(Money.ofCentavos(3), Money.ofCentavos(5).div(2))
        assertEquals(Money.ofCentavos(-3), Money.ofCentavos(-5).div(2))
        assertEquals(Money.ofCentavos(1), Money.ofCentavos(5).div(4))
        assertEquals(Money.ofCentavos(-1), Money.ofCentavos(-5).div(4))
    }
    @Test fun `division below a tie rounds toward zero`() {
        assertEquals(Money.ofCentavos(2), Money.ofCentavos(5).div(3))
        assertEquals(Money.ofCentavos(-2), Money.ofCentavos(-5).div(3))
    }
    @Test fun `parse rejects two signs`() {
        assertThrows(IllegalArgumentException::class.java) { Money.parse("+-5") }
        assertThrows(IllegalArgumentException::class.java) { Money.parse("-+5") }
    }
    @Test fun `division by zero throws ArithmeticException`() {
        assertThrows(ArithmeticException::class.java) { Money.ofCentavos(100).div(0) }
    }
    @Test fun `formatting uses peso symbol and two decimals`() {
        assertEquals("₱1,240.00", MoneyFormatter.format(Money.ofCentavos(124000)))
        assertEquals("₱0.05", MoneyFormatter.format(Money.ofCentavos(5)))
        assertEquals("-₱1,240.00", MoneyFormatter.format(Money.ofCentavos(-124000)))
    }
}
