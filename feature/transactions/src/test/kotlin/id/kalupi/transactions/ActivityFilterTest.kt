package id.kalupi.transactions

import androidx.room.Room
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.model.TransactionKind
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActivityFilterTest {

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: ActivityViewModel

    private val firstDate: LocalDate = LocalDate.of(2026, 12, 1)
    private val middleDate: LocalDate = LocalDate.of(2026, 12, 2)
    private val lastDate: LocalDate = LocalDate.of(2026, 12, 3)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 0, null, archived = false))
            db.accountDao().insert(AccountEntity("wallet", "Wallet", "CASH", 0, null, archived = false))
            db.accountDao().insert(AccountEntity("card", "Card", "CASH", 0, null, archived = false))
            db.categoryDao().insert(
                CategoryEntity(
                    id = "food",
                    name = "Food",
                    envelopeType = "STANDARD",
                    group = "Essentials",
                    rolloverEnabled = false,
                    archived = false,
                    goalTargetCentavos = null,
                    goalDate = null,
                ),
            )
            db.transactionDao().insert(
                TransactionEntity(
                    id = "tx-expense", accountId = "bank", kind = TransactionKind.EXPENSE.name,
                    amountCentavos = 4_000, date = firstDate.toString(), categoryId = "food",
                    transferGroupId = null, payee = "Store", note = null,
                    createdAt = "2026-12-01T00:00:00Z",
                ),
            )
            db.transactionDao().insert(
                TransactionEntity(
                    id = "tx-income", accountId = "wallet", kind = TransactionKind.INCOME.name,
                    amountCentavos = 10_000, date = middleDate.toString(), categoryId = null,
                    transferGroupId = null, payee = "Employer", note = null,
                    createdAt = "2026-12-02T00:00:00Z",
                ),
            )
            db.transactionDao().insert(
                TransactionEntity(
                    id = "tx-transfer", accountId = "card", kind = TransactionKind.TRANSFER_OUT.name,
                    amountCentavos = 6_000, date = lastDate.toString(), categoryId = null,
                    transferGroupId = "grp-1", payee = "Move", note = null,
                    createdAt = "2026-12-03T00:00:00Z",
                ),
            )
        }
        viewModel = ActivityViewModel(
            TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao()),
        )
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    // A stuck load must fail in seconds; a failed page must not look like a wrong count.
    private suspend fun awaitLoaded(): ActivityUiState =
        withTimeout(15_000) { viewModel.state.first { !it.isLoading } }
            .also { assertNull(it.error, "page load failed") }

    @Test fun `filtering by category keeps only that category`() = runBlocking {
        viewModel.setFilter(ActivityFilter(categoryId = "food"))
        val state = awaitLoaded()
        assertEquals(
            setOf("food"),
            state.groups.flatMap { it.rows }.mapNotNull { it.transaction.categoryId }.toSet(),
        )
    }

    @Test fun `the date range includes both edges`() = runBlocking {
        viewModel.setFilter(ActivityFilter(dateFrom = firstDate, dateTo = middleDate))
        val state = awaitLoaded()
        assertEquals(2, state.groups.sumOf { it.rows.size })
    }

    @Test fun `filters combine and clearing restores everything`() = runBlocking {
        viewModel.setFilter(ActivityFilter(accountId = "bank", kind = TransactionKind.EXPENSE))
        var state = awaitLoaded()
        assertEquals(1, state.groups.sumOf { it.rows.size })
        viewModel.setFilter(ActivityFilter())
        state = awaitLoaded()
        assertEquals(3, state.groups.sumOf { it.rows.size })
    }
}
