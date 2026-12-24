package id.kalupi.transactions

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.QuarantineRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.design.KalupiTheme
import id.kalupi.model.Money
import id.kalupi.model.QuarantineCandidate
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class QuarantineSemanticsTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: QuarantineViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 100_000, null, archived = false))
            val transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
            val quarantineRepository = QuarantineRepository(
                quarantineDao = db.quarantineDao(),
                merchantRuleDao = db.merchantRuleDao(),
                transactionRepository = transactionRepository,
                database = db,
            )
            quarantineRepository.enqueue(
                QuarantineCandidate(
                    id = "c1",
                    packageName = "com.globe.gcash.android",
                    rawText = "You paid P248 to GRAB",
                    amount = Money.ofPesos(248),
                    merchant = "GRAB",
                    postedAt = Instant.parse("2026-12-19T02:00:00Z"),
                ),
            )
            viewModel = QuarantineViewModel(
                quarantineRepository = quarantineRepository,
                accountRepository = AccountRepository(db.accountDao()),
            )
        }
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    @Test fun `a queued row announces amount and merchant and gates confirm until a category is learned`() {
        compose.setContent {
            KalupiTheme { QuarantineRoute(viewModel, categories = emptyList(), onBack = {}) }
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("GRAB", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        val headingNode = compose.onNodeWithText("Review notifications").fetchSemanticsNode()
        assertTrue(isHeading(headingNode.config))
        compose.onNodeWithText("₱248.00", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Expense ₱248.00 from GRAB", substring = true).assertIsDisplayed()

        // No learned category yet: Confirm is a disabled button before any Edit tap.
        val confirm = compose.onNodeWithText("Confirm")
        confirm.assertIsDisplayed().assertIsNotEnabled()
        assertEquals(Role.Button, runCatching { confirm.fetchSemanticsNode().config[SemanticsProperties.Role] }.getOrNull())
    }

    private fun isHeading(config: androidx.compose.ui.semantics.SemanticsConfiguration): Boolean =
        runCatching { config[SemanticsProperties.Heading]; true }.getOrDefault(false)
}
