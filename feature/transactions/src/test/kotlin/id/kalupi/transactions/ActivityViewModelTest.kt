package id.kalupi.transactions

import androidx.room.Room
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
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
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            db.accountDao().insert(
                AccountEntity("bank", "Bank", "BANK", 0, null, archived = false),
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
        viewModel = ActivityViewModel(TransactionRepository(db.transactionDao(), db.accountDao()))
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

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
        assertEquals("txn-60", state.groups.first().rows.first().id)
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
        assertEquals(60, state.groups.flatMap { it.rows }.map { it.id }.toSet().size)
    }
}
