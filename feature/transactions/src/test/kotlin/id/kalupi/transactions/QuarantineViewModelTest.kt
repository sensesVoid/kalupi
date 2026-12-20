package id.kalupi.transactions

import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.QuarantineRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.MerchantRuleEntity
import id.kalupi.model.Money
import id.kalupi.model.QuarantineCandidate
import id.kalupi.model.TransactionKind
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuarantineViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var quarantineRepository: QuarantineRepository
    private lateinit var scope: CoroutineScope
    private lateinit var viewModel: QuarantineViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 100_000, null, archived = false))
            db.categoryDao().insert(
                CategoryEntity("food", "Food", "SPENDABLE", "Essentials", false, false, null, null),
            )
            db.categoryDao().insert(
                CategoryEntity("transport", "Transport", "SPENDABLE", "Essentials", false, false, null, null),
            )
        }
        val transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
        quarantineRepository = QuarantineRepository(
            quarantineDao = db.quarantineDao(),
            merchantRuleDao = db.merchantRuleDao(),
            transactionRepository = transactionRepository,
            database = db,
        )
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        viewModel = QuarantineViewModel(
            quarantineRepository = quarantineRepository,
            accountRepository = AccountRepository(db.accountDao()),
            scope = scope,
        )
    }

    @After fun tearDown() {
        viewModel.close()
        scope.cancel()
        db.close()
    }

    private fun candidate(id: String = "c1", merchant: String = "GRAB") = QuarantineCandidate(
        id = id,
        packageName = "com.globe.gcash.android",
        rawText = "You paid P248 to $merchant",
        amount = Money.ofPesos(248),
        merchant = merchant,
        postedAt = Instant.parse("2026-12-19T02:00:00Z"),
    )

    // A wedged collection must fail the test in seconds, not hang the runner for hours.
    private suspend fun awaitState(predicate: (QuarantineUiState) -> Boolean): QuarantineUiState =
        withTimeout(15_000) { viewModel.state.first(predicate) }

    @Test fun `confirming a row creates the transaction and removes it from pending`() = runBlocking {
        quarantineRepository.enqueue(candidate())
        awaitState { it.rows.singleOrNull()?.candidate?.id == "c1" }

        viewModel.confirm("c1", "food", "bank")

        val state = awaitState { it.rows.isEmpty() }
        assertEquals(emptyList<QuarantineRow>(), state.rows)
        val transaction = db.transactionDao().all().single()
        assertEquals(Money.ofPesos(248).centavos, transaction.amountCentavos)
        assertEquals(TransactionKind.EXPENSE.name, transaction.kind)
        assertEquals("GRAB", transaction.payee)
        assertEquals("food", transaction.categoryId)
        assertEquals("bank", transaction.accountId)
    }

    @Test fun `ignoring removes the row without a transaction`() = runBlocking {
        quarantineRepository.enqueue(candidate())
        awaitState { it.rows.singleOrNull()?.candidate?.id == "c1" }

        viewModel.ignore("c1")

        awaitState { it.rows.isEmpty() }
        assertTrue(db.transactionDao().all().isEmpty())
    }

    @Test fun `the learned category is preselected for the same payee`() = runBlocking {
        db.merchantRuleDao().upsert(MerchantRuleEntity(payee = "GRAB", categoryId = "food"))
        quarantineRepository.enqueue(candidate())

        val state = awaitState { it.rows.singleOrNull()?.candidate?.id == "c1" }

        assertEquals("food", state.rows.single().learnedCategoryId)
    }

    @Test fun `the learned category preselects for a case variant of the payee`() = runBlocking {
        db.merchantRuleDao().upsert(MerchantRuleEntity(payee = "GRAB", categoryId = "food"))
        quarantineRepository.enqueue(candidate(merchant = "grab"))

        val state = awaitState { it.rows.singleOrNull()?.candidate?.id == "c1" }

        assertEquals("food", state.rows.single().learnedCategoryId)
    }

    @Test fun `a confirm error keeps the row and exposes a message`() = runBlocking {
        quarantineRepository.enqueue(candidate())
        awaitState { it.rows.singleOrNull()?.candidate?.id == "c1" }

        // An expense with no category is refused by the ledger, so the row must stay.
        viewModel.confirm("c1", null, "bank")

        val state = awaitState { it.error != null }
        assertNotNull(state.error)
        assertEquals(listOf("c1"), state.rows.map { it.candidate.id })
        assertTrue(db.transactionDao().all().isEmpty())
    }
}
