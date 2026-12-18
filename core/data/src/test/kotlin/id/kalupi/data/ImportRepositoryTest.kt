package id.kalupi.data

import androidx.room.Room
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.domain.importing.DateFormat
import id.kalupi.domain.importing.ImportMapping
import id.kalupi.domain.importing.SignRule
import id.kalupi.model.Money
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Real in-memory Room database, as in RepositoryTest; assertions are Jupiter per controller rule 3.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportRepositoryTest {

    private lateinit var db: KalupiDatabase
    private lateinit var repository: ImportRepository

    private val now: Instant = Instant.parse("2026-12-18T10:00:00Z")
    private val mapping = ImportMapping(
        dateColumn = 0,
        amountColumn = 1,
        descriptionColumn = 2,
        dateFormat = DateFormat.ISO,
        signRule = SignRule.AS_IS,
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ImportRepository(db)
    }

    @After fun tearDown() {
        db.close()
    }

    private suspend fun existing(id: String, kind: TransactionKind, centavos: Long, date: String, payee: String) {
        db.transactionDao().insert(
            TransactionEntity(
                id = id, accountId = "bank", kind = kind.name, amountCentavos = centavos,
                date = date, categoryId = if (kind == TransactionKind.EXPENSE) "food" else null,
                transferGroupId = null, payee = payee, note = null,
                createdAt = Instant.parse("2026-12-10T00:00:00Z").toString(),
            ),
        )
    }

    @Test fun `preview marks an exact duplicate and leaves a different amount or date unmarked`() = runBlocking {
        existing("t1", TransactionKind.EXPENSE, 50_000, "2026-12-15", "Grocery")
        val rows = listOf(
            listOf("2026-12-15", "-500.00", "Grocery"), // exact duplicate
            listOf("2026-12-16", "-300.00", "Dining"), // different date
            listOf("2026-12-15", "-200.00", "Grocery"), // different amount
        )
        val candidates = repository.preview(rows, mapping, "bank")
        assertEquals(3, candidates.size)
        assertTrue(candidates[0].isDuplicate)
        assertFalse(candidates[1].isDuplicate)
        assertFalse(candidates[2].isDuplicate)
    }

    @Test fun `preview skips junk and blank rows without throwing`() = runBlocking {
        val rows = listOf(
            listOf("2026-12-15", "not money", "X"),
            listOf("not a date", "100.00", "X"),
            listOf("2026-12-15"),
            listOf("2026-12-15", "0.00", "Zero"),
            listOf("2026-12-15", "100.00", "Fine"),
        )
        val candidates = repository.preview(rows, mapping, "bank")
        assertEquals(listOf("Fine"), candidates.map { it.payee })
    }

    @Test fun `the negate sign rule flips a positive amount`() = runBlocking {
        val rows = listOf(listOf("2026-12-15", "100.00", "Refund"))
        val candidates = repository.preview(rows, mapping.copy(signRule = SignRule.NEGATE), "bank")
        assertEquals(Money.ofPesos(-100), candidates.single().amount)
    }

    @Test fun `commit inserts only non-duplicates with the batch id and category rules`() = runBlocking {
        val batchId = "batch-1"
        val candidates = listOf(
            ImportCandidate(LocalDate.of(2026, 12, 15), Money.ofPesos(-40), "Store", isDuplicate = false),
            ImportCandidate(LocalDate.of(2026, 12, 16), Money.ofPesos(100), "Employer", isDuplicate = false),
            ImportCandidate(LocalDate.of(2026, 12, 17), Money.ofPesos(-10), "Stale", isDuplicate = true),
        )
        val inserted = repository.commit(batchId, candidates, "bank", "food", now)
        assertEquals(2, inserted)
        val rows = db.transactionDao().byImportBatch(batchId)
        assertEquals(2, rows.size)
        val expense = rows.single { it.kind == TransactionKind.EXPENSE.name }
        val income = rows.single { it.kind == TransactionKind.INCOME.name }
        assertEquals("food", expense.categoryId)
        assertEquals(4_000L, expense.amountCentavos)
        assertEquals(null, income.categoryId)
        assertEquals(10_000L, income.amountCentavos)
        assertEquals(now.toString(), expense.createdAt)
    }

    @Test fun `commit with an expense and no category fails and writes nothing`() = runBlocking {
        val candidates = listOf(
            ImportCandidate(LocalDate.of(2026, 12, 15), Money.ofPesos(-40), "Store", isDuplicate = false),
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.commit("batch-x", candidates, "bank", null, now) }
        }
        assertEquals(0, db.transactionDao().count())
    }

    @Test fun `reverse deletes exactly the batch and leaves earlier rows`() = runBlocking {
        existing("t1", TransactionKind.EXPENSE, 5_000, "2026-12-01", "Old")
        val batch = listOf(
            ImportCandidate(LocalDate.of(2026, 12, 15), Money.ofPesos(-40), "A", isDuplicate = false),
            ImportCandidate(LocalDate.of(2026, 12, 16), Money.ofPesos(50), "B", isDuplicate = false),
        )
        repository.commit("batch-1", batch, "bank", "food", now)
        repository.commit("batch-2", batch, "bank", "food", now)
        assertEquals(2, repository.reverse("batch-1"))
        assertEquals(0, db.transactionDao().byImportBatch("batch-1").size)
        assertEquals(2, db.transactionDao().byImportBatch("batch-2").size)
        assertEquals(3, db.transactionDao().count())
    }
}
