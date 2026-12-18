package id.kalupi.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DestinationTest {
    @Test
    fun `each route selects its own tab`() {
        Destination.entries.forEach { assertEquals(it, selectedDestination(it.route)) }
    }
    @Test
    fun `an unknown or null route falls back to home`() {
        assertEquals(Destination.HOME, selectedDestination(null))
        assertEquals(Destination.HOME, selectedDestination("nope"))
    }
}