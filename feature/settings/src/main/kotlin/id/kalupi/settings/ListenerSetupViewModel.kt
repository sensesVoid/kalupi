package id.kalupi.settings

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ListenerSetupUiState(
    val enabled: Boolean,
    val inactive: Boolean,
    val lastSeenText: String? = null,
)

/**
 * Health of the notification listener, kept context-free: `:app` injects the enabled check and
 * the last-seen timestamp the service stored. A listener that has never seen a notification is
 * not "inactive" — there is nothing to warn about yet.
 */
class ListenerSetupViewModel(
    private val enabled: () -> Boolean,
    private val lastSeen: () -> Instant?,
    private val clock: () -> Instant = Instant::now,
) {
    private val _state = MutableStateFlow(compute())
    val state: StateFlow<ListenerSetupUiState> = _state.asStateFlow()

    fun refresh() {
        _state.value = compute()
    }

    private fun compute(): ListenerSetupUiState {
        val isEnabled = enabled()
        val seen = lastSeen()
        val inactive = isEnabled && seen != null && clock().isAfter(seen.plus(INACTIVE_AFTER))
        return ListenerSetupUiState(
            enabled = isEnabled,
            inactive = inactive,
            lastSeenText = seen?.let { LAST_SEEN_FORMAT.format(it.atZone(ZoneId.systemDefault())) },
        )
    }

    private companion object {
        val INACTIVE_AFTER: Duration = Duration.ofDays(7)
        val LAST_SEEN_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
    }
}
