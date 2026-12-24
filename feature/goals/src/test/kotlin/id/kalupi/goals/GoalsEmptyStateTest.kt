package id.kalupi.goals

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.PeriodRepository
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
class GoalsEmptyStateTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var viewModel: GoalsViewModel

    @Before fun setUp() {
        val today = LocalDate.of(2026, 12, 18)
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val budgetRepository = BudgetRepository(
            db.accountDao(),
            db.transactionDao(),
            db.categoryDao(),
            db.allocationDao(),
            db.payScheduleDao(),
            today = { today },
        )
        viewModel = GoalsViewModel(
            budgetRepository = budgetRepository,
            periodRepository = PeriodRepository(db),
            isIrregular = false,
            today = { today },
            scope = scope,
        )
    }

    @After fun tearDown() {
        runBlocking { scope.coroutineContext[Job]?.cancelAndJoin() }
        db.close()
    }

    @Test fun `the goals list shows its empty state`() {
        compose.setContent {
            KalupiTheme {
                GoalsRoute(viewModel, onOpenPlan = {})
            }
        }
        val text = "Add a target to a category in Settings and it will show up here"
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text, substring = true).assertIsDisplayed()
    }
}
