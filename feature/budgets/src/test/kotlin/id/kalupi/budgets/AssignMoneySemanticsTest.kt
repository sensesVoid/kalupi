package id.kalupi.budgets

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.design.KalupiTheme
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AssignMoneySemanticsTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: PlanViewModel

    private val semiMonthly = PaySchedule(
        id = "semi-monthly",
        frequency = PayFrequency.SEMI_MONTHLY,
        anchorDay1 = 15,
        anchorDay2 = 30,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 100_000, null, archived = false))
            val budgetRepository = BudgetRepository(
                db.accountDao(), db.transactionDao(), db.categoryDao(), db.allocationDao(), db.payScheduleDao(),
            )
            budgetRepository.addCategory(
                Category(
                    id = "food",
                    name = "food",
                    envelopeType = EnvelopeType.SPENDABLE,
                    group = "Essentials",
                    rolloverEnabled = false,
                    archived = false,
                    goalTarget = null,
                    goalDate = null,
                ),
            )
            viewModel = PlanViewModel(
                periodRepository = PeriodRepository(db),
                budgetRepository = budgetRepository,
                today = { LocalDate.of(2026, 12, 20) },
            )
            viewModel.ensurePeriod(semiMonthly)
            withTimeout(15_000) { viewModel.state.first { it.openPeriod != null } }
        }
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    @Test fun `the envelope row and assign dialog expose labelled, gated controls`() {
        compose.setContent {
            KalupiTheme { PlanRoute(viewModel, schedule = semiMonthly) }
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("food").fetchSemanticsNodes().isNotEmpty()
        }

        // The row's figure is announced with its label and sign, and the overflow
        // icon button names its envelope and fills a 48dp target.
        compose.onNodeWithContentDescription("Available ₱0.00 in food", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Actions for food").assertHeightIsAtLeast(48.dp)

        // Open the envelope via its OnClick semantics action (row may sit below the fold).
        // The clickable row's OnClick carries the label "Assign money to food".
        val rowNode = compose.onAllNodesWithText("food").fetchSemanticsNodes().first()
        val onClickLabel = rowNode.config[SemanticsActions.OnClick].label
        assertTrue(onClickLabel == "Assign money to food")
        rowNode.config[SemanticsActions.OnClick].action?.invoke()

        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Assign to food").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Assign to food").assertIsDisplayed()
        compose.onNodeWithText("Amount").assertIsDisplayed()
        compose.onNodeWithText("Apply").assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextInput("300")
        compose.onNodeWithText("Apply").assertIsEnabled()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        Unit
    }
}
