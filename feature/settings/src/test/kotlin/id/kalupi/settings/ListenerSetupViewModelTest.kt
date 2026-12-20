package id.kalupi.settings

import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ListenerSetupViewModelTest {

    private val now: Instant = Instant.parse("2026-12-19T12:00:00Z")

    @Test fun `disabled listener is not enabled and not inactive`() {
        val viewModel = ListenerSetupViewModel(
            enabled = { false },
            lastSeen = { now.minus(Duration.ofDays(8)) },
            clock = { now },
        )

        val state = viewModel.state.value
        assertFalse(state.enabled)
        assertFalse(state.inactive)
    }

    @Test fun `enabled with no last seen is not inactive`() {
        val viewModel = ListenerSetupViewModel(
            enabled = { true },
            lastSeen = { null },
            clock = { now },
        )

        val state = viewModel.state.value
        assertTrue(state.enabled)
        assertFalse(state.inactive)
        assertNull(state.lastSeenText)
    }

    @Test fun `enabled with an old last seen is inactive`() {
        val viewModel = ListenerSetupViewModel(
            enabled = { true },
            lastSeen = { now.minus(Duration.ofDays(8)) },
            clock = { now },
        )

        val state = viewModel.state.value
        assertTrue(state.enabled)
        assertTrue(state.inactive)
        assertNotNull(state.lastSeenText)
        assertTrue(state.lastSeenText!!.contains(", 2026"))
    }

    @Test fun `enabled with a fresh last seen is not inactive`() {
        val viewModel = ListenerSetupViewModel(
            enabled = { true },
            lastSeen = { now.minus(Duration.ofDays(1)) },
            clock = { now },
        )

        val state = viewModel.state.value
        assertTrue(state.enabled)
        assertFalse(state.inactive)
        assertNotNull(state.lastSeenText)
    }

    @Test fun `last seen exactly seven days ago is not yet inactive`() {
        val viewModel = ListenerSetupViewModel(
            enabled = { true },
            lastSeen = { now.minus(Duration.ofDays(7)) },
            clock = { now },
        )

        assertFalse(viewModel.state.value.inactive)
    }

    @Test fun `refresh re-reads the injected values`() {
        var enabled = false
        var lastSeen: Instant? = null
        val viewModel = ListenerSetupViewModel(
            enabled = { enabled },
            lastSeen = { lastSeen },
            clock = { now },
        )
        assertFalse(viewModel.state.value.enabled)
        assertFalse(viewModel.state.value.inactive)

        enabled = true
        lastSeen = now.minus(Duration.ofDays(8))
        viewModel.refresh()

        val state = viewModel.state.value
        assertTrue(state.enabled)
        assertTrue(state.inactive)
        assertNotNull(state.lastSeenText)
    }
}
