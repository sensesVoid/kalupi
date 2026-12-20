package id.kalupi.capture

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import id.kalupi.KalupiApplication
import id.kalupi.domain.capture.NotificationParsers
import id.kalupi.model.QuarantineCandidate
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.launch

/**
 * Captures bank and wallet notifications into quarantine. It never writes to the ledger and
 * never logs notification content: a parse failure simply queues nothing.
 */
class KalupiNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Never let a malformed notification or a queueing error crash the system listener.
        try {
            val extras = sbn.notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val now = Instant.ofEpochMilli(sbn.postTime)
            val candidate = handleNotification(sbn.packageName, title, text, now) ?: return
            val container = (application as KalupiApplication).container
            markListenerSeen(applicationContext, now)
            container.scope.launch { container.quarantineRepository.enqueue(candidate) }
        } catch (e: RuntimeException) {
            // A dropped notification is better than a crash in the listener.
        }
    }
}

/**
 * The testable core: a parsed candidate for a supported package, or null. Never throws and
 * never logs; an unsupported package or an unclear notification is ignored rather than guessed.
 */
internal fun handleNotification(
    packageName: String,
    title: String?,
    text: String?,
    now: Instant,
): QuarantineCandidate? = try {
    val parsed = NotificationParsers.forPackage(packageName)?.parse(title ?: "", text ?: "")
    parsed?.let {
        QuarantineCandidate(
            id = UUID.randomUUID().toString(),
            packageName = packageName,
            rawText = listOfNotNull(title, text).joinToString(" "),
            amount = it.amount,
            merchant = it.merchant,
            postedAt = now,
        )
    }
} catch (e: RuntimeException) {
    null
}

/** True when the user granted this app notification access in system settings. */
fun isListenerEnabled(context: Context, packageName: String): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(packageName)

private const val LISTENER_PREFS = "kalupi_listener"
private const val LAST_SEEN = "last_seen"

internal fun markListenerSeen(context: Context, now: Instant) {
    context.getSharedPreferences(LISTENER_PREFS, Context.MODE_PRIVATE)
        .edit().putLong(LAST_SEEN, now.toEpochMilli()).apply()
}

internal fun listenerLastSeen(context: Context): Instant? =
    context.getSharedPreferences(LISTENER_PREFS, Context.MODE_PRIVATE)
        .getLong(LAST_SEEN, 0L).takeIf { it > 0L }?.let(Instant::ofEpochMilli)
