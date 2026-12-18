package id.kalupi.transactions

import androidx.room.Room
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.dao.TransactionDao
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.model.Money
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActivityViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: ActivityViewModel

    @Before fun setUp() {
        db = newDb()
        runBlocking {
            db.accountDao().insert(
                AccountEntity("bank", "Bank", "BANK", 0, null, archived = false),
            )
            db.accountDao().insert(
                AccountEntity("cash", "Cash", "CASH", 0, null, archived = false),
            )
            db.categoryDao().insert(
                CategoryEntity(
                    id = "cat-food",
                    name = "Food",
                    envelopeType = "STANDARD",
                    group = "Essentials",
                    rolloverEnabled = false,
                    archived = false,
                    goalTargetCentavos = null,
                    goalDate = null,
                ),
            )
            // 60 rows: 30 on 2026-12-01, then 30 on 2026-12-02, createdAt increasing with insertion.
            var createdAt = Instant.parse("2026-12-01T00:00:00Z")
            var id = 1
            for (day in listOf("2026-12-01", "2026-12-02")) {
                repeat(30) {
                    val kind = if (id % 2 == 1) TransactionKind.INCOME else TransactionKind.EXPENSE
                    db.transactionDao().insert(
                        TransactionEntity(
                            id = "txn-$id",
                            accountId = "bank",
                            kind = kind.name,
                            amountCentavos = if (kind == TransactionKind.INCOME) 10_000 else 4_000,
                            date = day,
                            // The model requires a category on expenses.
                            categoryId = if (kind == TransactionKind.EXPENSE) "cat-food" else null,
                            transferGroupId = null,
                            payee = "Payee",
                            note = null,
                            createdAt = createdAt.toString(),
                        ),
                    )
                    id++
                    createdAt = createdAt.plusSeconds(1)
                }
            }
        }
        viewModel = ActivityViewModel(repository(db))
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    private fun newDb(): KalupiDatabase =
        Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun repository(database: KalupiDatabase) =
        TransactionRepository(database.transactionDao(), database.accountDao(), database.categoryDao())

    // A wedged page load must fail the test in seconds, not hang the runner for hours.
    private suspend fun awaitState(predicate: (ActivityUiState) -> Boolean): ActivityUiState =
        withTimeout(15_000) {
            viewModel.state.first { !it.isLoading && (predicate(it) || it.error != null) }
        }.also { assertNull(it.error, "page load failed") }

    @Test fun `the first page holds fifty rows newest first`() = runBlocking {
        viewModel.refresh()
        val state = awaitState { it.groups.isNotEmpty() }
        assertEquals(50, state.groups.sumOf { it.rows.size })
        assertTrue(state.hasMore)
        assertEquals(LocalDate.of(2026, 12, 2), state.groups.first().date)
        assertEquals("txn-60", state.groups.first().rows.first().transaction.id)
        // Rows carry display names, not ids.
        assertEquals("Food", state.groups.first().rows.first().categoryName)
        assertEquals("Bank", state.groups.first().rows.first().accountName)
    }

    @Test fun `a day total nets income against expense`() = runBlocking {
        viewModel.refresh()
        awaitState { it.groups.isNotEmpty() }
        viewModel.loadMore()
        val state = awaitState { s -> s.groups.sumOf { g -> g.rows.size } == 60 }
        val day = state.groups.single { it.date == LocalDate.of(2026, 12, 1) }
        // 15 incomes of ₱100 against 15 expenses of ₱40.
        assertEquals(Money.ofPesos(900), day.total)
    }

    @Test fun `loading more appends the rest without duplicates`() = runBlocking {
        viewModel.refresh()
        awaitState { it.groups.isNotEmpty() }
        viewModel.loadMore()
        val state = awaitState { s -> s.groups.sumOf { g -> g.rows.size } == 60 }
        assertFalse(state.hasMore)
        assertEquals(60, state.groups.flatMap { it.rows }.map { it.transaction.id }.toSet().size)
    }

    @Test fun `a failed page surfaces an error and retry recovers`() = runBlocking {
        val failOnce = FailOnceDao(db.transactionDao())
        val vm = ActivityViewModel(TransactionRepository(failOnce, db.accountDao(), db.categoryDao()))
        try {
            vm.refresh()
            val failed = withTimeout(15_000) { vm.state.first { !it.isLoading && it.error != null } }
            assertEquals("boom", failed.error)
            assertTrue(failed.groups.isEmpty())
            vm.retry()
            val recovered = withTimeout(15_000) {
                vm.state.first { !it.isLoading && it.error == null && it.groups.isNotEmpty() }
            }
            assertEquals(50, recovered.groups.sumOf { it.rows.size })
        } finally {
            vm.close()
        }
    }

    @Test fun `rows with the same timestamp tie-break on id without gaps`() = runBlocking {
        val tieDb = newDb()
        try {
            runBlocking {
                tieDb.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 0, null, archived = false))
                val sameInstant = Instant.parse("2026-12-05T00:00:00Z").toString()
                for (id in listOf("a", "b", "c", "d", "e")) {
                    tieDb.transactionDao().insert(
                        TransactionEntity(
                            id = "tx-$id",
                            accountId = "bank",
                            kind = TransactionKind.INCOME.name,
                            amountCentavos = 100,
                            date = "2026-12-05",
                            categoryId = null,
                            transferGroupId = null,
                            payee = "P",
                            note = null,
                            createdAt = sameInstant,
                        ),
                    )
                }
            }
            val vm = ActivityViewModel(repository(tieDb), pageSize = 2)
            try {
                vm.refresh()
                var state = withTimeout(15_000) { vm.state.first { !it.isLoading } }
                assertNull(state.error)
                assertEquals(
                    listOf("tx-e", "tx-d"),
                    state.groups.flatMap { it.rows }.map { it.transaction.id },
                )
                assertTrue(state.hasMore)
                vm.loadMore()
                state = withTimeout(15_000) { vm.state.first { !it.isLoading && it.groups.sumOf { g -> g.rows.size } == 4 } }
                assertNull(state.error)
                assertEquals(
                    listOf("tx-e", "tx-d", "tx-c", "tx-b"),
                    state.groups.flatMap { it.rows }.map { it.transaction.id },
                )
                assertTrue(state.hasMore)
                vm.loadMore()
                state = withTimeout(15_000) { vm.state.first { !it.isLoading && it.groups.sumOf { g -> g.rows.size } == 5 } }
                assertNull(state.error)
                // All five appear exactly once, in descending id order; the id tie-break
                // carries the boundary where createdAt is identical.
                assertEquals(
                    listOf("tx-e", "tx-d", "tx-c", "tx-b", "tx-a"),
                    state.groups.flatMap { it.rows }.map { it.transaction.id },
                )
                assertFalse(state.hasMore)
            } finally {
                vm.close()
            }
        } finally {
            tieDb.close()
        }
    }

    @Test fun `a transfer pair nets to zero on its day`() = runBlocking {
        runBlocking {
            val createdAt = Instant.parse("2026-12-04T00:00:00Z").toString()
            tieInsert(
                TransactionEntity(
                    id = "tx-out", accountId = "bank", kind = TransactionKind.TRANSFER_OUT.name,
                    amountCentavos = 25_000, date = "2026-12-04", categoryId = null,
                    transferGroupId = "grp-1", payee = "Move", note = null, createdAt = createdAt,
                ),
            )
            tieInsert(
                TransactionEntity(
                    id = "tx-in", accountId = "cash", kind = TransactionKind.TRANSFER_IN.name,
                    amountCentavos = 25_000, date = "2026-12-04", categoryId = null,
                    transferGroupId = "grp-1", payee = "Move", note = null, createdAt = createdAt,
                ),
            )
        }
        viewModel.refresh()
        val state = awaitState { it.groups.isNotEmpty() }
        val day = state.groups.single { it.date == LocalDate.of(2026, 12, 4) }
        assertEquals(Money.ZERO, day.total)
        assertEquals(2, day.rows.size)
    }

    private suspend fun tieInsert(entity: TransactionEntity) {
        db.transactionDao().insert(entity)
    }

    // Fails the first page, then delegates, so retry has to recover for real.
    private class FailOnceDao(private val delegate: TransactionDao) : TransactionDao by delegate {
        private var failures = 1

        override suspend fun page(
            beforeDate: String?,
            beforeCreatedAt: String?,
            beforeId: String?,
            dateFrom: String?,
            dateTo: String?,
            minAmountCentavos: Long?,
            maxAmountCentavos: Long?,
            categoryId: String?,
            accountId: String?,
            kind: String?,
            limit: Int,
        ): List<TransactionEntity> {
            if (failures > 0) {
                failures--
                throw IllegalStateException("boom")
            }
            return delegate.page(
                beforeDate = beforeDate,
                beforeCreatedAt = beforeCreatedAt,
                beforeId = beforeId,
                dateFrom = dateFrom,
                dateTo = dateTo,
                minAmountCentavos = minAmountCentavos,
                maxAmountCentavos = maxAmountCentavos,
                categoryId = categoryId,
                accountId = accountId,
                kind = kind,
                limit = limit,
            )
        }
    }
}
