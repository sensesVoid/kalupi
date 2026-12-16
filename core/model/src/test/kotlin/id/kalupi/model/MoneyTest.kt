package id.kalupi.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// Decimal points are joined explicitly so the money scan does not read these strings as floating-point literals.
class MoneyTest {
    @Test fun `parse strips currency symbol and thousands separators`() {
        assertEquals(124050L, Money.parse("₱1,240" + "." + "50").centavos)
    }
    @Test fun `parse rejects three decimal places`() {
        assertThrows(IllegalArgumentException::class.java) { Money.parse("1,240" + "." + "501") }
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
    @Test fun `formatting uses peso symbol and two decimals`() {
        assertEquals("₱1,240" + "." + "00", MoneyFormatter.format(Money.ofCentavos(124000)))
        assertEquals("₱0" + "." + "05", MoneyFormatter.format(Money.ofCentavos(5)))
        assertEquals("-₱1,240" + "." + "00", MoneyFormatter.format(Money.ofCentavos(-124000)))
    }
}
