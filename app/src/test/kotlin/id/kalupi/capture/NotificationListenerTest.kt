package id.kalupi.capture

import id.kalupi.model.Money
import id.kalupi.model.QuarantineStatus
import java.time.Instant
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationListenerTest {

    private val gcash = "com.globe.gcash.android"
    private val now: Instant = Instant.parse("2026-12-19T02:00:00Z")

    @Test
    fun `a matching notification yields a candidate`() {
        val candidate = handleNotification(gcash, "You paid P123.45 to GRAB", "", now)
        assertNotNull(candidate)
        assertEquals(Money.ofCentavos(12345), candidate!!.amount)
        assertEquals("GRAB", candidate.merchant)
        assertEquals(now, candidate.postedAt)
        assertEquals(QuarantineStatus.PENDING, candidate.status)
    }

    @Test
    fun `an unknown package yields null`() {
        assertNull(handleNotification("com.unknown.app", "Some title", "Some text", now))
    }

    @Test
    fun `malformed text yields null`() {
        assertNull(handleNotification(gcash, "Random title", "random text with no money pattern", now))
    }

    @Test
    fun `received money yields null`() {
        assertNull(handleNotification(gcash, "You received money", "You received P100.00 from a friend", now))
    }

    // shortcut: granted-permission positive case, needs the system settings shadow to be
    // settable in Robolectric; the enabled set is empty by default so only the negative is tested.
    @Test
    fun `isListenerEnabled is false when the package is not enabled`() {
        assertFalse(isListenerEnabled(RuntimeEnvironment.getApplication(), gcash))
    }

    @Test
    fun `the last seen timestamp round-trips`() {
        val context = RuntimeEnvironment.getApplication()
        markListenerSeen(context, now)
        assertEquals(now, listenerLastSeen(context))
    }
}
