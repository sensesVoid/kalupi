package id.kalupi.data

import androidx.room.Room
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.model.Money
import id.kalupi.model.QuarantineCandidate
import id.kalupi.model.QuarantineStatus
import id.kalupi.model.TransactionKind
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuarantineRepositoryTest {

    private lateinit var db: KalupiDatabase
    private lateinit var repository: QuarantineRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = QuarantineRepository(
            quarantineDao = db.quarantineDao(),
            merchantRuleDao = db.merchantRuleDao(),
            transactionRepository = TransactionRepository(
                db.transactionDao(),
                db.accountDao(),
                db.categoryDao(),
            ),
            database = db,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seed() {
        db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 100_000, null, false))
        db.categoryDao().insert(
            CategoryEntity("food", "Food", "SPENDABLE", "Essentials", false, false, null, null),
        )
    }

    private fun candidate() = QuarantineCandidate(
        id = "c1",
        packageName = "com.globe.gcash.android",
        rawText = "You paid P248 to GRAB",
        amount = Money.ofPesos(248),
        merchant = "GRAB",
        postedAt = Instant.parse("2026-12-19T02:00:00Z"),
    )

    @Test
    fun `enqueue appears as pending`() = runBlocking {
        seed()
        assertTrue(repository.enqueue(candidate()))
        val pending = repository.observePending().first().single()
        assertEquals(Money.ofPesos(248), pending.amount)
        assertEquals("GRAB", pending.merchant)
    }

    @Test
    fun `a duplicate candidate is not enqueued twice`() = runBlocking {
        seed()
        assertTrue(repository.enqueue(candidate()))
        assertTrue(!repository.enqueue(candidate()))
        assertEquals(1, repository.observePending().first().size)
    }

    @Test
    fun `confirm creates exactly one transaction and marks it confirmed`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        assertTrue(repository.confirm("c1", "food", "bank"))
        val transaction = db.transactionDao().all().single()
        assertEquals(Money.ofPesos(248).centavos, transaction.amountCentavos)
        assertEquals(TransactionKind.EXPENSE.name, transaction.kind)
        assertEquals("GRAB", transaction.payee)
        assertEquals(QuarantineStatus.CONFIRMED.name, db.quarantineDao().byId("c1")!!.status)
    }

    @Test
    fun `confirm with a category learns the rule`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        repository.confirm("c1", "food", "bank")
        assertEquals("food", repository.learnedCategoryFor("GRAB"))
    }

    @Test
    fun `ignore marks it and creates nothing`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        repository.ignore("c1")
        assertEquals(QuarantineStatus.IGNORED.name, db.quarantineDao().byId("c1")!!.status)
        assertTrue(db.transactionDao().all().isEmpty())
    }

    @Test
    fun `confirming twice creates exactly one transaction`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        assertTrue(repository.confirm("c1", "food", "bank"))
        assertTrue(!repository.confirm("c1", "food", "bank"))
        assertEquals(1, db.transactionDao().all().size)
    }

    @Test
    fun `confirm after ignore creates nothing`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        repository.ignore("c1")
        assertTrue(!repository.confirm("c1", "food", "bank"))
        assertTrue(db.transactionDao().all().isEmpty())
        assertEquals(QuarantineStatus.IGNORED.name, db.quarantineDao().byId("c1")!!.status)
    }

    @Test
    fun `ignore after confirm is a no-op`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        repository.confirm("c1", "food", "bank")
        repository.ignore("c1")
        assertEquals(QuarantineStatus.CONFIRMED.name, db.quarantineDao().byId("c1")!!.status)
        assertEquals(1, db.transactionDao().all().size)
    }

    @Test
    fun `the learned category lookup is case-insensitive`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        repository.confirm("c1", "food", "bank")
        assertEquals("food", repository.learnedCategoryFor("grab"))
    }

    @Test
    fun `a failed confirm stays pending and creates nothing`() = runBlocking {
        seed()
        repository.enqueue(candidate())
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.confirm("c1", "food", "missing-account") }
        }
        assertEquals(QuarantineStatus.PENDING.name, db.quarantineDao().byId("c1")!!.status)
        assertTrue(db.transactionDao().all().isEmpty())
    }
}
