package id.kalupi.settings

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class LlmSettingsViewModelTest {

    @Test
    fun `ui state toString never contains the api key`() {
        val state = LlmSettingsUiState(apiKey = "super-secret-key")
        assertFalse(state.toString().contains("super-secret-key"))
    }
}
