package id.kalupi.debts

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.DebtRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.design.KalupiTheme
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
class DebtsEmptyStateTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: DebtsViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val debtRepository = DebtRepository(
            db.debtDao(),
            db.debtPaymentDao(),
            TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao()),
            db,
        )
        viewModel = DebtsViewModel(debtRepository, AccountRepository(db.accountDao()))
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    @Test fun `the debts list shows its empty state`() {
        compose.setContent {
            KalupiTheme {
                DebtsRoute(viewModel, onOpenPlan = {})
            }
        }
        val text = "Add a credit card account in Settings, or a term loan here"
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text, substring = true).assertIsDisplayed()
    }
}
