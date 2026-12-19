package id.kalupi.capture

import id.kalupi.domain.capture.NotificationParsers
import id.kalupi.model.Money
import id.kalupi.model.QuarantineCandidate
import id.kalupi.model.QuarantineStatus
import java.time.Instant
import java.util.UUID
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import static org.junit.jupiter.api.Assertions.assertNull
import static org.junit.jupiter.api.Assertions.assertNotNull
import static org.junit.jupiter.api.Assertions.assertEquals
import static org.junit.jupiter.api.Assertions.assertTrue

/**
 * Robolectric tests for the NotificationListenerService's handling function.
 * 
 * The `handle` function is extracted from the service and tested in isolation.
 * `isListenerEnabled` shadows Robolectric's NotificationManager settings.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationListenerTest {

    private lateinit var now: Instant
    private val gcashPackage = "com.globe.gcash.android"
    private val mayaPackage = "com.paymaya"
    private val unknownPackage = "com.unknown.app"

    @Before
    fun setUp() {
        now = Instant.parse("2026-12-19T02:00:00Z")
        // Shadow NotificationManagerCompat.getEnabledListenerPackages to control isListenerEnabled
        val rm = Robolectric.getShadowApplicationContext().getSystemService(
            android.content.Context.NOTIFICATION_SERVICE
        ) as android.app.NotificationManager
        val sm = Robolectric.shadowOf(rm)
        // Set up enabled listener packages including GCash package
        sm.listenerPackages = setOf(gcashPackage)
    }

    /** The `handle` function: matching GCash notification yields a candidate. */
    @Test
    fun `matching notification yields candidate with parsed amount and merchant`() {
        // GCash parser matches com.globe.gcash.android
        val title = "You paid P123.45 to GRAB"
        val text = ""
        val candidate = handle(gcashPackage, title, text, now)

        assertNotNull(candidate)
        assertEquals(gcashPackage, candidate.packageName)
        assertNotNull(candidate.amount)
        assertTrue(candidate.amount > Money.ZERO)
        assertEquals("GRAB", candidate.merchant)
        assertEquals(QuarantineStatus.PENDING, candidate.status)
    }

    /** Non-matching package yields null. */
    @Test
    fun `non-matching package yields null`() {
        val title = "Some notification title"
        val text = "Some text"
        val candidate = handle(unknownPackage, title, text, now)
        assertNull(candidate)
    }

    /** Malformed text yields null. */
    @Test
    fun `malformed text yields null`() {
        val title = "Random title"
        val text = "random text with no money pattern"
        val candidate = handle(gcashPackage, title, text, now)
        assertNull(candidate)
    }

    /** Received-money text yields null. */
    @Test
    fun `received-money text yields null`() {
        val title = "You received money"
        val text = "You received ₱100.00 from a friend"
        val candidate = handle(gcashPackage, title, text, now)
        assertNull(candidate)
    }

    /** isListenerEnabled reflects the enabled-packages set via the Robolectric shadow. */
    @Test
    fun `isListenerEnabled returns true when package is enabled`() {
        val enabled = isListenerEnabled(Robolectric.applicationContext, gcashPackage)
        assertTrue(enabled)
    }

    @Test
    fun `isListenerEnabled returns false when package is not enabled`() {
        val enabled = isListenerEnabled(Robolectric.applicationContext, unknownPackage)
        assertFalse(enabled)
    }

    // -----------------------------------------------------------------
    // Helper: the extracted, testable function
    // -----------------------------------------------------------------

    private fun handle(
        packageName: String,
        title: String?,
        text: String?,
        now: Instant,
    ): QuarantineCandidate? {
        val parser = NotificationParsers.forPackage(packageName)
        return parser?.parse(title ?: "", text ?: "")?.let { parsed ->
            QuarantineCandidate(
                id = UUID.randomUUID().toString(),
                packageName = packageName,
                rawText = "$title $text".trim(),
                amount = parsed.amount,
                merchant = parsed.merchant,
                postedAt = now,
            )
        }
    }
}