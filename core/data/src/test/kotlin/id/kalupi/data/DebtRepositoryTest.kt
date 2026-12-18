package id.kalupi.data

import androidx.room.Room
import id.kalupi.data.mapper.toDebtPayment
import id.kalupi.database.KalupiDatabase
import id.kalupi.model.Debt
import id.kalupi.model.DebtPayment
import id.kalupi.model.Money
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Real in-memory Room database, as in RepositoryTest; assertions are Jupiter per controller rule 3.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebtRepositoryTest {

    private lateinit var db: KalupiDatabase
    private lateinit var repository: DebtRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = DebtRepository(
            db.debtDao(),
            db.debtPaymentDao(),
            TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao()),
            db,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a credit line debt round-trips through the database`() = runBlocking {
        val debt = Debt(
            "d1", "Card", isCreditLine = true, openingBalance = null, annualRate = 2999,
            termPeriods = null, fixedPayment = null, minimumPayment = Money.ofPesos(500), dueDay = 15,
        )
        repository.add(debt)
        val saved = repository.debts().single()
        assertEquals("Card", saved.name)
        assertEquals(Money.ofPesos(500), saved.minimumPayment)
        assertEquals(debt, saved)
        assertEquals(debt, repository.observeDebts().first().single())
    }

    @Test
    fun `a term loan debt round-trips through the database`() = runBlocking {
        val debt = Debt(
            "d2", "Salary loan", isCreditLine = false,
            openingBalance = Money.ofPesos(120_000), annualRate = 1200, termPeriods = 24,
            fixedPayment = Money.ofPesos(5_658), minimumPayment = null, dueDay = 30,
        )
        repository.add(debt)
        assertEquals(debt, repository.debts().single())
    }

    @Test
    fun `a recorded payment round-trips through the database`() = runBlocking {
        val payment = DebtPayment(
            "p1", "d1", Money.ofPesos(500), Money.ofPesos(400), Money.ofPesos(100),
            LocalDate.of(2026, 12, 18), "txn-1",
        )
        repository.recordPayment(payment)
        assertEquals(1, db.debtPaymentDao().count())
        assertEquals(payment, db.debtPaymentDao().all().single().toDebtPayment())
    }

    @Test
    fun `a credit line without a minimum payment is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            Debt(
                "d1", "Card", isCreditLine = true, openingBalance = null, annualRate = null,
                termPeriods = null, fixedPayment = null, minimumPayment = null, dueDay = 15,
            )
        }
    }

    @Test
    fun `a credit line with an opening balance is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            Debt(
                "d1", "Card", isCreditLine = true, openingBalance = Money.ofPesos(1_000),
                annualRate = null, termPeriods = null, fixedPayment = null,
                minimumPayment = Money.ofPesos(500), dueDay = 15,
            )
        }
    }

    @Test
    fun `a term loan without a fixed payment is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            Debt(
                "d2", "Salary loan", isCreditLine = false,
                openingBalance = Money.ofPesos(120_000), annualRate = null, termPeriods = 24,
                fixedPayment = null, minimumPayment = null, dueDay = 30,
            )
        }
    }

    @Test
    fun `a due day outside 1 to 31 is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            Debt(
                "d1", "Card", isCreditLine = true, openingBalance = null, annualRate = null,
                termPeriods = null, fixedPayment = null, minimumPayment = Money.ofPesos(500), dueDay = 32,
            )
        }
    }

    @Test
    fun `a debt payment requires principal plus interest to equal the amount`() {
        assertThrows(IllegalArgumentException::class.java) {
            DebtPayment(
                "p1", "d1", Money.ofPesos(100), Money.ofPesos(90), Money.ofPesos(20),
                LocalDate.of(2026, 12, 18), "txn-1",
            )
        }
    }
}
