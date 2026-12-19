package id.kalupi.insights

import id.kalupi.data.BudgetRepository
import id.kalupi.data.MarketRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.data.ai.LlmClientFactory
import id.kalupi.model.Money
import id.kalupi.domain.ai.*
import id.kalupi.model.LlmProvider
import id.kalupi.security.SecretStore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * Robolectric + in-memory Room tests for [AiAdvisorViewModel].
 *
 * Rules observed:
 *   - JUnit 5 assertions (assertThrows, assertEquals, etc.)
 *   - Money is Long centavos
 *   - TDD: failing test first, then implement
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AiAdvisorViewModelTest {

    @Test fun `testNoProviderSetupNeeded`() {
        // Arrange: SecretStore that always returns null for API key
        val secretStore = SecretStore(RuntimeEnvironment.getApplication())

        // Arrange: LlmSettingsRepository that returns null from observe()
        val sharedPrefs = android.preference.PreferenceManager
            .getDefaultSharedPreferences(RuntimeEnvironment.getApplication())
        val settingsRepo = id.kalupi.data.LlmSettingsRepository(secretStore, sharedPrefs)

        // Arrange: LlmClientFactory that always returns null
        val factory = object : LlmClientFactory(settingsRepo, secretStore) {
            override fun create(): id.kalupi.domain.ai.LlmClient? = null
        }

        // Act
        val viewModel = AiAdvisorViewModel(
            budgetRepository = null as BudgetRepository,
            marketRepository = null as MarketRepository,
            periodRepository = null as PeriodRepository,
            llmClientFactory = factory,
            scope = CoroutineScope(Dispatchers.Default),
        )

        viewModel.analyze()

        // Assert
        assert(viewModel.state.value is id.kalupi.insights.AiAdvisorState.SetupNeeded) {
            "expected SetupNeeded, got ${viewModel.state.value}"
        }
    }

    @Test fun `testFirstAnalyzeConsentNeeded`() {
        // TODO: implement
    }

    @Test fun `testConsentThenAnalyzeSuggestions`() {
        // TODO: implement
    }

    @Test fun `testApplyAssignSuggestion`() {
        // TODO: implement
    }

    @Test fun `testMalformedReplyError`() {
        // TODO: implement
    }

    @Test fun `testLlmExceptionError`() {
        // TODO: implement
    }
}