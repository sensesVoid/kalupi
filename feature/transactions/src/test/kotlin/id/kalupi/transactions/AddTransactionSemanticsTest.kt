package id.kalupi.transactions

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.BudgetRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.design.KalupiTheme
import java.time.Instant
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
class AddTransactionSemanticsTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: AddTransactionViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            db.accountDao().insert(AccountEntity("cash", "Cash", "CASH", 0, null, archived = false))
            db.categoryDao().insert(
                CategoryEntity("food", "Food", "SPENDABLE", "Essentials", false, false, null, null),
            )
        }
        viewModel = AddTransactionViewModel(
            accountRepository = AccountRepository(db.accountDao()),
            budgetRepository = BudgetRepository(
                db.accountDao(), db.transactionDao(), db.categoryDao(), db.allocationDao(), db.payScheduleDao(),
            ),
            transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao()),
            today = { LocalDate.of(2026, 12, 16) },
            now = { Instant.parse("2026-12-16T10:00:00Z") },
        )
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    @Test fun `the add sheet exposes labelled controls and a save gate`() {
        runBlocking { withTimeout(15_000) { viewModel.state.first { it.accounts.isNotEmpty() } } }
        compose.setContent {
            KalupiTheme { AddTransactionSheet(viewModel) {} }
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Add transaction").fetchSemanticsNodes().isNotEmpty()
        }

        // Sheet heading is a heading; the amount field carries its "Amount" label.
        val headingNode = compose.onNodeWithText("Add transaction").fetchSemanticsNode()
        assertTrue(isHeading(headingNode.config))
        compose.onNodeWithText("Amount").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        // Below the fold in the test window: assert the label exists, not that it is on screen.
        assertTrue(compose.onAllNodesWithText("Account").fetchSemanticsNodes().isNotEmpty())

        // Expense starts selected, Save is gated until amount + category are chosen.
        compose.onNodeWithText("Expense").assertIsSelected()
        compose.onNodeWithText("Save").assertIsNotEnabled()

        // Category chips are at least 48dp tall.
        compose.onNodeWithText("Food").assertHeightIsAtLeast(48.dp)
        // The chip sits below the test window's fold, so invoke its OnClick semantics action
        // directly instead of injecting a touch at off-window coordinates.
        compose.onNodeWithText("Food").fetchSemanticsNode().config[SemanticsActions.OnClick].action?.invoke()
        compose.onNodeWithText("Food").assertIsSelected()
        compose.onNode(hasSetTextAction()).performTextInput("40")
        val uiState = viewModel.state.value
        assertTrue("category=${uiState.categoryId} amount=${uiState.amount} text=${uiState.amountText}", uiState.categoryId != null && uiState.amount != null)
        compose.onNodeWithText("Save").assertIsEnabled()
        Unit
    }

    private fun isHeading(config: androidx.compose.ui.semantics.SemanticsConfiguration): Boolean =
        runCatching { config[SemanticsProperties.Heading]; true }.getOrDefault(false)
}
