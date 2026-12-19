package id.kalupi.insights

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.MarketRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.domain.ai.AiAction
import id.kalupi.domain.ai.AiSuggestion
import id.kalupi.domain.ai.LlmClient
import id.kalupi.domain.ai.LlmException
import id.kalupi.domain.ai.LlmMessage
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AiAdvisorViewModelTest {

    private val databases = mutableListOf<KalupiDatabase>()
    private val scopes = mutableListOf<CoroutineScope>()
    private lateinit var budget: BudgetRepository
    private lateinit var periods: PeriodRepository

    private val schedule = PaySchedule(
        id = "semi-monthly",
        frequency = PayFrequency.SEMI_MONTHLY,
        anchorDay1 = 15,
        anchorDay2 = 30,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    @After fun tearDown() {
        scopes.forEach { it.cancel() }
        databases.forEach { it.close() }
    }

    private class FakeClient(
        private val reply: String? = null,
        private val failure: Exception? = null,
    ) : LlmClient {
        var calls = 0

        override suspend fun complete(messages: List<LlmMessage>): String {
            calls++
            failure?.let { throw it }
            return reply ?: error("no reply configured")
        }
    }

    private suspend fun viewModel(client: LlmClient?): AiAdvisorViewModel {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        databases += db
        db.accountDao().insert(
            AccountEntity(
                id = "bank",
                name = "Bank",
                type = "BANK",
                openingBalanceCentavos = Money.ofPesos(1_000).centavos,
                debtId = null,
                archived = false,
            ),
        )
        budget = BudgetRepository(
            db.accountDao(),
            db.transactionDao(),
            db.categoryDao(),
            db.allocationDao(),
            db.payScheduleDao(),
        )
        budget.addCategory(
            Category(
                id = "food",
                name = "Food",
                envelopeType = EnvelopeType.SPENDABLE,
                group = "Essentials",
                rolloverEnabled = false,
                archived = false,
                goalTarget = null,
                goalDate = null,
            ),
        )
        periods = PeriodRepository(db)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        return AiAdvisorViewModel(
            budgetRepository = budget,
            marketRepository = MarketRepository(db.marketProductDao(), db.marketPriceDao()),
            periodRepository = periods,
            llmClientProvider = { client },
            scope = scope,
        )
    }

    private fun validReply(): String =
        """{"suggestions": [{"title": "Fund food", "rationale": "Food is short",
            "action": "ASSIGN", "figure": 500, "categoryId": "food"}]}"""

    @Test fun `no provider shows the setup state`() = runBlocking {
        val viewModel = viewModel(client = null)
        viewModel.analyze()
        assertTrue(viewModel.state.value is AiAdvisorState.SetupNeeded)
    }

    @Test fun `the first analyze asks for consent and sends nothing`() = runBlocking {
        val client = FakeClient(reply = validReply())
        val viewModel = viewModel(client)
        viewModel.analyze()
        assertEquals(AiAdvisorState.ConsentNeeded, viewModel.state.value)
        assertEquals(0, client.calls)
    }

    @Test fun `consent then analyze emits the parsed suggestions`() = runBlocking {
        val client = FakeClient(reply = validReply())
        val viewModel = viewModel(client)
        viewModel.giveConsent()
        val state = withTimeout(15_000) {
            viewModel.state.first { it is AiAdvisorState.Suggestions }
        } as AiAdvisorState.Suggestions
        assertEquals(AiAction.Assign("food", Money.ofPesos(5)), state.list.single().action)
        assertEquals(1, client.calls)
    }

    @Test fun `applying an assign suggestion writes it through the repository`() = runBlocking {
        val viewModel = viewModel(FakeClient(reply = validReply()))
        periods.ensureOpenPeriod(schedule, LocalDate.of(2026, 12, 20))
        viewModel.apply(
            AiSuggestion(
                title = "Fund food",
                rationale = "Food is short",
                action = AiAction.Assign("food", Money.ofPesos(5)),
                figure = Money.ofPesos(5),
            ),
        )
        val food = budget.observeEnvelopes().first().single { it.category.id == "food" }
        assertEquals(Money.ofPesos(5), food.assigned)
        assertEquals(AiAdvisorState.Idle, viewModel.state.value)
    }

    @Test fun `a malformed reply is an error with a readable message`() = runBlocking {
        val viewModel = viewModel(FakeClient(reply = "not json at all"))
        viewModel.giveConsent()
        val state = withTimeout(15_000) {
            viewModel.state.first { it is AiAdvisorState.Error }
        } as AiAdvisorState.Error
        assertTrue(state.message.isNotBlank())
    }

    @Test fun `a provider failure is surfaced with its message`() = runBlocking {
        val viewModel = viewModel(FakeClient(failure = LlmException(401, "invalid key")))
        viewModel.giveConsent()
        val state = withTimeout(15_000) {
            viewModel.state.first { it is AiAdvisorState.Error }
        } as AiAdvisorState.Error
        assertEquals("invalid key", state.message)
    }

    @Test fun `an offline failure is explained instead of the socket message`() = runBlocking {
        val viewModel = viewModel(FakeClient(failure = java.io.IOException("Unable to resolve host")))
        viewModel.giveConsent()
        val state = withTimeout(15_000) {
            viewModel.state.first { it is AiAdvisorState.Error }
        } as AiAdvisorState.Error
        assertTrue(state.message.contains("No connection"))
    }
}
