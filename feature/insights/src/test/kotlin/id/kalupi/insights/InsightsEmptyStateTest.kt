package id.kalupi.insights

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.DebtRepository
import id.kalupi.data.MarketRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.design.KalupiTheme
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InsightsEmptyStateTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var insightsViewModel: InsightsViewModel
    private lateinit var aiAdvisorViewModel: AiAdvisorViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val today = LocalDate.of(2026, 12, 20)
        val budget = BudgetRepository(
            db.accountDao(),
            db.transactionDao(),
            db.categoryDao(),
            db.allocationDao(),
            db.payScheduleDao(),
        )
        val transactions = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
        val periods = PeriodRepository(db)
        val debts = DebtRepository(db.debtDao(), db.debtPaymentDao(), transactions, db)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        insightsViewModel = InsightsViewModel(
            budgetRepository = budget,
            transactionRepository = transactions,
            periodRepository = periods,
            debtRepository = debts,
            clock = { today },
            scope = scope,
        )
        aiAdvisorViewModel = AiAdvisorViewModel(
            budgetRepository = budget,
            marketRepository = MarketRepository(db.marketProductDao(), db.marketPriceDao()),
            periodRepository = periods,
            llmClientProvider = { null },
            scope = scope,
        )
    }

    @After fun tearDown() {
        runBlocking { scope.coroutineContext[Job]?.cancelAndJoin() }
        db.close()
    }

    @Test fun `the insights screen shows its empty state`() {
        compose.setContent {
            KalupiTheme {
                InsightsScreen(
                    viewModel = aiAdvisorViewModel,
                    insightsViewModel = insightsViewModel,
                    onBack = {},
                )
            }
        }
        val text = "Add income, spending or a debt and your charts will appear here"
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text, substring = true).assertIsDisplayed()
    }
}
