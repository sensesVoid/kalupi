package id.kalupi.capture

import android.app.Notification
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import id.kalupi.KalupiApplication
import id.kalupi.model.Money
import id.kalupi.model.QuarantineStatus
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertTrue
import org.robolectric.Robolectric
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
    fun `handling the same posted notification twice enqueues it once at its post time`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val repository = (context as KalupiApplication).container.quarantineRepository
        val postTime = now.toEpochMilli()
        val notification = Notification.Builder(context, "test")
            .setContentTitle("You paid P123.45 to GRAB")
            .setContentText("")
            .build()
        val sbn = StatusBarNotification(
            gcash, gcash, 1, null, 0, 0, 0, notification,
            UserHandle.getUserHandleForUid(0), postTime,
        )
        val controller = Robolectric.buildService(KalupiNotificationListener::class.java)
        val service = controller.create().get()
        try {
            service.onNotificationPosted(sbn)
            service.onNotificationPosted(sbn)
            val pending = withTimeout(15_000) { repository.observePending().first { it.isNotEmpty() } }
            delay(750)
            val after = repository.observePending().first()
            assertEquals(1, after.size)
            assertEquals(now, after.single().postedAt)
            assertTrue(pending.single().amount == Money.ofCentavos(12345))
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `the last seen timestamp round-trips`() {
        val context = RuntimeEnvironment.getApplication()
        markListenerSeen(context, now)
        assertEquals(now, listenerLastSeen(context))
    }
}
