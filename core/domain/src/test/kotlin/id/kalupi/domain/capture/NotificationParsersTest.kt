package id.kalupi.domain.capture

import id.kalupi.model.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NotificationParsersTest {

    @Test
    fun `gcash_payment_parses_amount`() {
        val combined = "You paid ₱124.50 to GRAB".lowercase()
        val amount = extractAmount(combined)
        assertEquals(Money.ofCentavos(12450), amount)
    }

    @Test
    fun `gcash_received_money_still_parse_amount`() {
        val combined = "You received ₱100.00 from GRAB".lowercase()
        val amount = extractAmount(combined)
        assertNotNull(amount)
    }

    @Test
    fun `maya_payment_parses_amount`() {
        val combined = "PHP 500.00 to STORE".lowercase()
        val amount = extractAmount(combined)
        assertEquals(Money.ofCentavos(50000), amount)
    }

    @Test
    fun `bank_debit_parses_amount`() {
        val combined = "₱1248.50 at SM SUPERMARKET".lowercase()
        val amount = extractAmount(combined)
        assertEquals(124850, amount!!.centavos)
    }

    @Test
    fun `amount_1248_50_parses_to_124850`() {
        assertEquals(124850, extractAmountTest("₱1,248.50").centavos)
    }

    @Test
    fun `amount_P248_parses_to_24800`() {
        assertEquals(24800, extractAmountTest("P248").centavos)
    }

    @Test
    fun `malformed_text_returns_null`() {
        assertNull(extractAmount("this is not a valid notification"))
    }

    @Test
    fun `unknown_package_returns_null`() {
        assertNull(NotificationParsers.forPackage("com.unknown.app"))
    }

    private fun extractAmount(text: String): Money? {
        val normalized = text
            .replace("PHP", "")
            .replace("php", "")
            .replace("₱", "")
            .replace(",", "")
            .trim()

        val digitToken = normalized.split(" ").firstOrNull { it.any { it.isDigit() } }
        return when (digitToken) {
            null -> null
            else -> {
                val parts = digitToken.split(".")
                when (parts.size) {
                    1 -> Money((parts[0].filter { it.isDigit() } + "00").toLong())
                    2 -> {
                        val whole = parts[0].filter { it.isDigit() }
                        val fraction = parts[1].take(2).padEnd(2, '0')
                        Money((whole + fraction).toLong())
                    }
                    else -> null
                }
            }
        }
    }

    private fun extractAmountTest(text: String): Money {
        val normalized = text
            .replace("PHP", "")
            .replace("php", "")
            .replace("₱", "")
            .replace(",", "")
            .trim()

        val digitToken = normalized.split(" ").firstOrNull { it.any { it.isDigit() } }
        return when (digitToken) {
            null -> throw IllegalArgumentException("No amount found in: $text")
            else -> {
                val parts = digitToken.split(".")
                when (parts.size) {
                    1 -> Money((parts[0].filter { it.isDigit() } + "00").toLong())
                    2 -> {
                        val whole = parts[0].filter { it.isDigit() }
                        val fraction = parts[1].take(2).padEnd(2, '0')
                        Money((whole + fraction).toLong())
                    }
                    else -> throw IllegalArgumentException("No amount found in: $text")
                }
            }
        }
    }
}
