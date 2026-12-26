package id.kalupi.domain.capture

import id.kalupi.model.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NotificationParsersTest {

    @Test
    fun `gcash payment parses amount and merchant`() {
        val parsed = NotificationParsers.forPackage("com.globe.gcash.android")?.parse("You paid ₱124.50 to GRAB", "")
        assertEquals(Money.ofCentavos(12450), parsed?.amount)
        assertEquals("GRAB", parsed?.merchant)
    }

    @Test
    fun `maya payment parses amount and merchant`() {
        val parsed = NotificationParsers.forPackage("com.paymaya")?.parse("You paid PHP 500.00 to STORE", "")
        assertEquals(Money.ofCentavos(50000), parsed?.amount)
        assertEquals("STORE", parsed?.merchant)
    }

    @Test
    fun `bank payment parses amount and merchant`() {
        val parsed = NotificationParsers.forPackage("com.bpi.ng.app")?.parse("You paid ₱1,248.50 at SM SUPERMARKET", "")
        assertEquals(Money.ofCentavos(124850), parsed?.amount)
        assertEquals("SM SUPERMARKET", parsed?.merchant)
    }

    @Test
    fun `the merchant stops before a reference suffix`() {
        val parsed = NotificationParsers.forPackage("com.globe.gcash.android")
            ?.parse("You paid ₱248.00 to GRAB. Ref 88231", "")
        assertEquals("GRAB", parsed?.merchant)
    }

    @Test
    fun `received money returns null`() {
        val gcashPackage = "com.globe.gcash.android"
        val mayaPackage = "com.paymaya"
        val bankPackage = "com.bpi.ng.app"
        assertNull(NotificationParsers.forPackage(gcashPackage)?.parse("You have received ₱100.00 from GRAB", ""))
        assertNull(NotificationParsers.forPackage(mayaPackage)?.parse("Received ₱100.00 from STORE", ""))
        assertNull(NotificationParsers.forPackage(bankPackage)?.parse("You received ₱100.00 from SM", ""))
    }

    @Test
    fun `a payment with no merchant parses to null`() {
        val parsed = NotificationParsers.forPackage("com.globe.gcash.android")?.parse("You paid ₱100.00", "")
        assertNull(parsed)
    }

    @Test
    fun `amount with commas parses to centavos`() {
        val parsed = NotificationParsers.forPackage("com.globe.gcash.android")?.parse("You paid ₱1,248.50 to GRAB", "")
        assertEquals(124850, parsed?.amount?.centavos)
    }

    @Test
    fun `standalone P amount parses`() {
        val parsed = NotificationParsers.forPackage("com.globe.gcash.android")?.parse("You paid P248 to GRAB", "")
        assertEquals(Money.ofCentavos(24800), parsed?.amount)
    }

    @Test
    fun `a reference before the amount does not win over the real amount`() {
        val parsed = NotificationParsers.forPackage("com.globe.gcash.android")?.parse(
            "Ref 88231 on 2026-12-19: You paid ₱1,248.50 to GRAB",
            ""
        )
        assertEquals(Money.ofCentavos(124850), parsed?.amount)
        assertEquals("GRAB", parsed?.merchant)
    }

    @Test
    fun `a three-decimal fraction parses to null`() {
        assertNull(NotificationParsers.forPackage("com.globe.gcash.android")?.parse("You paid ₱100.123 to GRAB", ""))
    }

    @Test
    fun `malformed text parses to null`() {
        val pkg = "com.globe.gcash.android"
        val parsed = NotificationParsers.forPackage(pkg)?.parse("Random title", "random text with no money")
        assertNull(parsed)
    }

    @Test
    fun `unknown package returns null`() {
        assertNull(NotificationParsers.forPackage("com.unknown.app"))
    }

    @Test
    fun `an amount that would overflow is ignored`() {
        val pkg = "com.globe.gcash.android"
        assertNull(NotificationParsers.forPackage(pkg)?.parse("You paid ₱99,999,999,999,999,999 to GRAB", ""))
        assertNull(NotificationParsers.forPackage(pkg)?.parse("You paid ₱99999999999999999999 to GRAB", ""))
    }
}
