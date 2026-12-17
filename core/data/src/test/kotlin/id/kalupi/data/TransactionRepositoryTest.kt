package id.kalupi.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toTransaction
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.dao.AccountDao
import id.kalupi.database.dao.CategoryDao
import id.kalupi.database.dao.TransactionDao
import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Money
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment

// R3 (as in DaoTest): the runner is Robolectric's JUnit 4 runner bridged onto the JUnit
// Platform; assertions are Jupiter per controller rule 10. runBlocking rather than runTest
// because Room dispatches queries to its own executor.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TransactionRepositoryTest {

    private lateinit var db: KalupiDatabase
    private lateinit var repository: TransactionRepository
    private lateinit var transactionDao: TransactionDao
    private lateinit var accountDao: AccountDao
    private lateinit var categoryDao: CategoryDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        transactionDao = db.transactionDao()
        accountDao = db.accountDao()
        categoryDao = db.categoryDao()
        // Seed required accounts for Task 4 tests
        runBlocking {
            accountDao.insert(AccountEntity(id = "bank", name = "Bank", type = "BANK", openingBalanceCentavos = 0, debtId = null, archived = false))
            accountDao.insert(AccountEntity(id = "card", name = "Card", type = "CREDIT_LINE", openingBalanceCentavos = 0, debtId = "debt-card", archived = false))
        }
        repository = TransactionRepository(transactionDao, accountDao, categoryDao)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `saving into an unknown account fails loudly`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.add(anExpense(accountId = "ghost"))
            }
        }
    }

    @Test
    fun `income on a credit line is rejected at the write boundary`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.add(anIncome(accountId = "card"))
            }
        }
    }

    @Test
    fun `a transfer inserts both legs or neither`() {
        val repo = repository
        runBlocking {
            val out = aTransfer(TransactionKind.TRANSFER_OUT, accountId = "bank", id = "same", group = "g1")
            val into = aTransfer(TransactionKind.TRANSFER_IN, accountId = "card", id = "same", group = "g1")
            assertThrows(SQLiteConstraintException::class.java) { runBlocking { repo.addTransfer(out, into) } }
            assertEquals(0, transactionDao.count())
        }
    }

    @Test
    fun `a transfer requires opposite kinds, equal amounts and two accounts`() {
        val repo = repository
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.addTransfer(aTransfer(TransactionKind.TRANSFER_OUT, "bank"), aTransfer(TransactionKind.TRANSFER_OUT, "card")) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.addTransfer(aTransfer(TransactionKind.TRANSFER_OUT, "bank", amount = Money.ofPesos(5)), aTransfer(TransactionKind.TRANSFER_IN, "card", amount = Money.ofPesos(6))) }
        }
    }

    @Test
    fun `an edit is revalidated and leaves the stored row unchanged when rejected`() {
        val repo = repository
        runBlocking {
            val saved = anExpense(accountId = "bank")
            repo.add(saved)
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repo.update(saved.copy(accountId = "card", kind = TransactionKind.INCOME)) }
            }
            assertEquals(saved.amount, repository.transactionsFor(saved.categoryId!!, saved.date, saved.date).single().amount)
        }
    }

    private fun anExpense(accountId: String = "bank", amount: Money = Money.ofPesos(10), date: LocalDate = LocalDate.of(2026, 12, 16), categoryId: String? = "food", note: String? = null): Transaction {
        return Transaction(
            id = "exp-1",
            accountId = accountId,
            kind = TransactionKind.EXPENSE,
            amount = amount,
            date = date,
            categoryId = categoryId,
            transferGroupId = null,
            payee = "Payee",
            note = note,
            createdAt = java.time.Instant.parse("2026-12-16T00:00:00Z"),
        )
    }

    private fun anIncome(accountId: String = "bank", amount: Money = Money.ofPesos(10), date: LocalDate = LocalDate.of(2026, 12, 16), categoryId: String? = "food", note: String? = null): Transaction {
        return Transaction(
            id = "inc-1",
            accountId = accountId,
            kind = TransactionKind.INCOME,
            amount = amount,
            date = date,
            categoryId = categoryId,
            transferGroupId = null,
            payee = "Payee",
            note = note,
            createdAt = java.time.Instant.parse("2026-12-16T00:00:00Z"),
        )
    }

    private fun aTransfer(kind: TransactionKind, accountId: String, id: String = "same", group: String = "g1", amount: Money = Money.ofPesos(10), date: LocalDate = LocalDate.of(2026, 12, 16)): Transaction {
        return Transaction(
            id = id,
            accountId = accountId,
            kind = kind,
            amount = amount,
            date = date,
            categoryId = null,
            transferGroupId = group,
            payee = "Payee",
            note = null,
            createdAt = java.time.Instant.parse("2026-12-16T00:00:00Z"),
        )
    }
}