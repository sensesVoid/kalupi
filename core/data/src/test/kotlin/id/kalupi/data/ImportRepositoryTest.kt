package id.kalupi.data

import id.kalupi.data.ImportCandidate
import id.kalupi.data.ImportRepository
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.domain.importing.ImportMapping
import id.kalupi.domain.importing.DateFormat
import id.kalupi.domain.importing.SignRule
import id.kalupi.model.Money
import java.time.LocalDate
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportRepositoryTest {

    private val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        id.kalupi.database.KalupiDatabase::class.java,
    )

    @Before
    fun setUp() {
        val db = helper.createDatabase("import-test", 3) as id.kalupi.database.KalupiDatabase
        repository = ImportRepository(db)
    }

    private var repository: ImportRepository? = null

    // ------------------------------------------------------------------
    // preview
    // ------------------------------------------------------------------

    @Test
    fun `preview marks an exact duplicate and leaves a different amount or date unmarked`() = runBlocking {
        val rows = listOf(
            listOf("2026-12-15", "500.00", "Grocery"),
            listOf("2026-12-16", "300.00", "Dining"),
            listOf("2026-12-15", "200.00", "Grocery"),
        )

        val mapping = ImportMapping(
            dateColumn = 0,
            amountColumn = 1,
            descriptionColumn = 2,
            dateFormat = DateFormat.ISO,
            signRule = SignRule.AS_IS,
        )

        val candidates = repository?.preview(rows, mapping, "acct1") ?: error("no repository")

        assertTrue(candidates[0].isDuplicate)
        assertTrue(candidates[1].isDuplicate == false)
        assertTrue(candidates[2].isDuplicate == false)
    }

    @Test
    fun `junk row and blank row are skipped without throwing`() = runBlocking {
        val mapping = ImportMapping(
            dateColumn = 0,
            amountColumn = 1,
            descriptionColumn = 2,
            dateFormat = DateFormat.ISO,
            signRule = SignRule.AS_IS,
        )

        val rows = listOf(
            listOf("not-a-date", "500.00", "Grocery"),
            listOf("2026-12-15", "not-amount", "Grocery"),
            listOf("", ""),
            listOf("2026-12-15", "100.00", "Cafe"),
        )

        val candidates = repository?.preview(rows, mapping, "acct1") ?: error("no repository")

        assertEquals(1, candidates.size)
    }

    @Test
    fun `sign rule NEGATE flips a positive CSV amount to a negative candidate`() = runBlocking {
        val mapping = ImportMapping(
            dateColumn = 0,
            amountColumn = 1,
            descriptionColumn = 2,
            dateFormat = DateFormat.ISO,
            signRule = SignRule.NEGATE,
        )

        val rows = listOf(
            listOf("2026-12-15", "100.00", "Cafe"),
            listOf("2026-12-16", "200.00", "Travel"),
        )

        val candidates = repository?.preview(rows, mapping, "acct1") ?: error("no repository")

        assertTrue(candidates[0].amount.isNegative)
        assertTrue(candidates[1].amount.isNegative)
        assertEquals(Money.ofCentavos(100), candidates[0].amount)
        assertEquals(Money.ofCentavos(200), candidates[1].amount)
    }

    // ------------------------------------------------------------------
    // commit
    // ------------------------------------------------------------------

    @Test
    fun `commit inserts only non-duplicates with the batch id`() = runBlocking {
        val candidates = listOf(
            ImportCandidate(
                date = LocalDate.of(2026, 12, 15),
                amount = Money.ofCentavos(50000),
                payee = "Grocery",
                isDuplicate = false,
            ),
            ImportCandidate(
                date = LocalDate.of(2026, 12, 16),
                amount = Money.ofCentavos(30000),
                payee = "Dining",
                isDuplicate = false,
            ),
        )

        val mapping = ImportMapping(
            dateColumn = 0,
            amountColumn = 1,
            descriptionColumn = 2,
            dateFormat = DateFormat.ISO,
            signRule = SignRule.AS_IS,
        )

        val previewed = repository?.preview(
            listOf(
                listOf("2026-12-15", "500.00", "Grocery"),
                listOf("2026-12-16", "300.00", "Dining"),
            ),
            mapping,
            "acct1",
        ) ?: error("no repository")

        val inserted = repository?.commit(
            batchId = "new-batch",
            candidates = previewed,
            accountId = "acct1",
            categoryId = "cat1",
        ) ?: error("no repository")

        assertEquals(1, inserted)

        val allTxns = repository?.transactionDao?.all() ?: error("no dao")
        val batchTxns = allTxns.filter { it.importBatchId == "new-batch" }
        assertEquals(1, batchTxns.size)

        val insertedTxn = batchTxns.first()
        assertEquals("EXPENSE", insertedTxn.kind)
        assertEquals("cat1", insertedTxn.categoryId)
    }

    @Test
    fun `commit with an expense and a null category fails and writes nothing`() = runBlocking {
        val candidates = listOf(
            ImportCandidate(
                date = LocalDate.of(2026, 12, 15),
                amount = Money.ofCentavos(10000),
                payee = "Cafe",
                isDuplicate = false,
            ),
        )

        assertThrows(IllegalArgumentException::class.java) {
            repository?.commit(
                batchId = "fail-batch",
                candidates = candidates,
                accountId = "acct1",
                categoryId = null,
            ) ?: error("no repository")
        }

        val allTxns = repository?.transactionDao?.all() ?: error("no dao")
        val failBatchTxns = allTxns.filter { it.importBatchId == "fail-batch" }
        assertEquals(0, failBatchTxns.size)
    }

    // ------------------------------------------------------------------
    // reverse
    // ------------------------------------------------------------------

    @Test
    fun `reverse deletes exactly the batch and leaves earlier rows`() = runBlocking {
        // Seed two transactions in the database directly
        val db = helper.createDatabase("import-test-rv", 3) as id.kalupi.database.KalupiDatabase
        val txnDao = db.transactionDao()
        txnDao.insert(
            TransactionEntity(
                id = "early1",
                accountId = "acct1",
                kind = "EXPENSE",
                amountCentavos = 50000,
                date = "2026-12-10",
                categoryId = "cat1",
                transferGroupId = null,
                payee = "Old",
                note = null,
                createdAt = "2026-01-01",
                importBatchId = "old-batch",
            )
        )
        txnDao.insert(
            TransactionEntity(
                id = "batch1",
                accountId = "acct1",
                kind = "EXPENSE",
                amountCentavos = 30000,
                date = "2026-12-15",
                categoryId = "cat1",
                transferGroupId = null,
                payee = "New",
                note = null,
                createdAt = "2026-01-01",
                importBatchId = "new-batch",
            )
        )

        // Also create a fresh repository for this test
        val repo = ImportRepository(db)

        val initialCount = repo?.transactionDao?.all()?.size ?: 0
        assertTrue(initialCount >= 2)

        val reverseCount = repo?.reverse("new-batch") ?: error("no repository")

        assertEquals(1, reverseCount)

        val remainingTxns = repo?.transactionDao?.all() ?: error("no dao")
        assertEquals(initialCount - 1, remainingTxns.size)

        val batchTxns = remainingTxns.filter { it.id == "batch1" }
        assertEquals(0, batchTxns.size)
    }
}