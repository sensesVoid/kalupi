package id.kalupi.transactions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.QuarantineRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.design.KalupiTheme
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
class QuarantineEmptyStateTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: QuarantineViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 100_000, null, archived = false))
        }
        val transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
        val quarantineRepository = QuarantineRepository(
            quarantineDao = db.quarantineDao(),
            merchantRuleDao = db.merchantRuleDao(),
            transactionRepository = transactionRepository,
            database = db,
        )
        viewModel = QuarantineViewModel(
            quarantineRepository = quarantineRepository,
            accountRepository = AccountRepository(db.accountDao()),
        )
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    @Test fun `the quarantine list shows its empty state`() {
        compose.setContent {
            KalupiTheme {
                QuarantineRoute(viewModel, categories = emptyList(), onBack = {})
            }
        }
        val text = "Parsed bank and wallet notifications will show up here for you to confirm"
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text, substring = true).assertIsDisplayed()
    }
}
