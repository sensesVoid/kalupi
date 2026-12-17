package id.kalupi.transactions

import androidx.room.Room
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.model.Money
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

// Fixture crossed so each filter clause changes the result on its own:
//   tx-expense  EXPENSE  ₱40    bank    food  2026-12-01
//   tx-income   INCOME   ₱100   wallet  —     2026-12-02
//   tx-transfer TRANSFER ₱60    card    —     2026-12-03
//   tx-expense2 EXPENSE  ₱25    card    food  2026-12-02
//   tx-income2  INCOME   ₱12.50 bank    —     2026-12-03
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
            insert("tx-expense", "bank", TransactionKind.EXPENSE, 4_000, firstDate, "food", null, "2026-12-01T00:00:00Z")
            insert("tx-income", "wallet", TransactionKind.INCOME, 10_000, middleDate, null, null, "2026-12-02T00:00:00Z")
            insert("tx-transfer", "card", TransactionKind.TRANSFER_OUT, 6_000, lastDate, null, "grp-1", "2026-12-03T00:00:00Z")
            insert("tx-expense2", "card", TransactionKind.EXPENSE, 2_500, middleDate, "food", null, "2026-12-02T00:00:01Z")
            insert("tx-income2", "bank", TransactionKind.INCOME, 1_250, lastDate, null, null, "2026-12-03T00:00:01Z")
        }
        viewModel = ActivityViewModel(
            TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao()),
        )
    }

    private suspend fun insert(
        id: String,
        accountId: String,
        kind: TransactionKind,
        centavos: Long,
        date: LocalDate,
        categoryId: String?,
        transferGroupId: String?,
        createdAt: String,
    ) {
        db.transactionDao().insert(
            TransactionEntity(
                id = id, accountId = accountId, kind = kind.name, amountCentavos = centavos,
                date = date.toString(), categoryId = categoryId, transferGroupId = transferGroupId,
                payee = "Payee", note = null, createdAt = createdAt,
            ),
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

    private fun ActivityUiState.rowIds(): Set<String> =
        groups.flatMap { it.rows }.map { it.transaction.id }.toSet()

    @Test fun `filtering by category keeps only that category`() = runBlocking {
        viewModel.setFilter(ActivityFilter(categoryId = "food"))
        val state = awaitLoaded()
        // Two of the five rows are food; a no-op filter would return all five.
        assertEquals(setOf("tx-expense", "tx-expense2"), state.rowIds())
        assertEquals(setOf("food"), state.groups.flatMap { it.rows }.mapNotNull { it.transaction.categoryId }.toSet())
    }

    @Test fun `the date range includes both edges`() = runBlocking {
        viewModel.setFilter(ActivityFilter(dateFrom = firstDate, dateTo = middleDate))
        val state = awaitLoaded()
        assertEquals(3, state.groups.sumOf { it.rows.size })
        assertEquals(setOf("tx-expense", "tx-income", "tx-expense2"), state.rowIds())
    }

    @Test fun `each date bound works alone and includes its edge`() = runBlocking {
        viewModel.setFilter(ActivityFilter(dateFrom = middleDate))
        var state = awaitLoaded()
        assertEquals(setOf("tx-income", "tx-transfer", "tx-expense2", "tx-income2"), state.rowIds())

        viewModel.setFilter(ActivityFilter(dateTo = middleDate))
        state = awaitLoaded()
        assertEquals(setOf("tx-expense", "tx-income", "tx-expense2"), state.rowIds())
    }

    @Test fun `amount range filters on centavos and includes both edges`() = runBlocking {
        // ₱25 and ₱60 are on the edges; dropping either bound lets ₱100 or ₱12.50 in.
        viewModel.setFilter(ActivityFilter(minAmount = Money.ofPesos(25), maxAmount = Money.ofPesos(60)))
        val state = awaitLoaded()
        assertEquals(setOf("tx-expense", "tx-transfer", "tx-expense2"), state.rowIds())
    }

    @Test fun `filters combine and clearing restores everything`() = runBlocking {
        viewModel.setFilter(ActivityFilter(accountId = "bank", kind = TransactionKind.EXPENSE))
        var state = awaitLoaded()
        // bank alone has two rows and EXPENSE alone has two; only their intersection is one.
        assertEquals(setOf("tx-expense"), state.rowIds())
        viewModel.setFilter(ActivityFilter())
        state = awaitLoaded()
        assertEquals(5, state.groups.sumOf { it.rows.size })
    }
}
