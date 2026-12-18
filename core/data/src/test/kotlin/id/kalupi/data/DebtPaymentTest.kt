package id.kalupi.data

import androidx.room.Room
import id.kalupi.data.mapper.toEntity
import id.kalupi.database.KalupiDatabase
import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Category
import id.kalupi.model.Debt
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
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
class DebtPaymentTest {

    private lateinit var db: KalupiDatabase
    private lateinit var repository: DebtRepository
    private lateinit var accountRepository: AccountRepository

    private val date: LocalDate = LocalDate.of(2026, 12, 18)
    private val now: Instant = Instant.parse("2026-12-18T10:00:00Z")

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accountRepository = AccountRepository(db.accountDao())
        repository = DebtRepository(
            db.debtDao(),
            db.debtPaymentDao(),
            TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao()),
            db,
        )
        runBlocking {
            db.accountDao().insert(
                Account("cash", "Cash", AccountType.CASH, Money.ofPesos(10_000), null, false).toEntity(),
            )
            db.accountDao().insert(
                Account("card", "Card", AccountType.CREDIT_LINE, Money.ofPesos(-5_000), "d1", false).toEntity(),
            )
            db.debtDao().insert(
                Debt(
                    id = "d1", name = "Card", isCreditLine = true, openingBalance = null,
                    annualRate = 2999, termPeriods = null, fixedPayment = null,
                    minimumPayment = Money.ofPesos(500), dueDay = 15,
                ).toEntity(),
            )
            db.categoryDao().insert(
                Category(
                    id = "debt-service", name = "Debt service", envelopeType = EnvelopeType.DEBT_SERVICE,
                    group = "Bills", rolloverEnabled = false, archived = false,
                    goalTarget = null, goalDate = null,
                ).toEntity(),
            )
        }
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun `a card payment writes a transfer pair and one payment row`() = runBlocking {
        val payment = repository.payCreditLine(
            fromAccountId = "cash",
            cardAccountId = "card",
            debtId = "d1",
            amount = Money.ofPesos(200),
            principal = Money.ofPesos(150),
            interest = Money.ofPesos(50),
            date = date,
            now = now,
        )
        assertEquals(Money.ofPesos(200), payment.amount)
        assertEquals(Money.ofPesos(150), payment.principal)
        assertEquals(Money.ofPesos(50), payment.interest)

        val rows = db.transactionDao().all()
        assertEquals(2, rows.size)
        val out = rows.single { it.kind == TransactionKind.TRANSFER_OUT.name }
        val into = rows.single { it.kind == TransactionKind.TRANSFER_IN.name }
        assertEquals("cash", out.accountId)
        assertEquals("card", into.accountId)
        assertEquals(out.transferGroupId, into.transferGroupId)
        assertEquals(out.amountCentavos, into.amountCentavos)
        assertEquals(out.date, into.date)
        assertEquals(out.id, payment.transactionId)

        assertEquals(1, db.debtPaymentDao().count())
        // Cash pays out; the card's negative balance moves toward zero.
        val balances = accountRepository.balances()
        assertEquals(Money.ofPesos(9_800), balances["cash"])
        assertEquals(Money.ofPesos(-4_800), balances["card"])
    }

    @Test fun `a term payment writes one expense with the debt service category`() = runBlocking {
        val payment = repository.payTermLoan(
            debtId = "d1",
            accountId = "cash",
            debtServiceCategoryId = "debt-service",
            amount = Money.ofPesos(300),
            principal = Money.ofPesos(250),
            interest = Money.ofPesos(50),
            date = date,
            now = now,
        )
        assertEquals(Money.ofPesos(300), payment.amount)
        val expense = db.transactionDao().all().single()
        assertEquals(TransactionKind.EXPENSE.name, expense.kind)
        assertEquals("debt-service", expense.categoryId)
        assertEquals(expense.id, payment.transactionId)
        assertEquals(1, db.debtPaymentDao().count())
        assertEquals(Money.ofPesos(9_700), accountRepository.balances()["cash"])
    }

    @Test fun `a mismatched split throws and writes nothing`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.payCreditLine(
                    fromAccountId = "cash",
                    cardAccountId = "card",
                    debtId = "d1",
                    amount = Money.ofPesos(100),
                    principal = Money.ofPesos(90),
                    interest = Money.ofPesos(20), // 90 + 20 != 100
                    date = date,
                    now = now,
                )
            }
        }
        // The transfer is written before the payment row; the transaction must roll it back.
        runBlocking {
            assertEquals(0, db.transactionDao().count())
            assertEquals(0, db.debtPaymentDao().count())
        }
    }

    @Test fun `paying a card from itself fails before writing anything`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.payCreditLine(
                    fromAccountId = "cash",
                    cardAccountId = "cash",
                    debtId = "d1",
                    amount = Money.ofPesos(100),
                    principal = Money.ofPesos(50),
                    interest = Money.ofPesos(50),
                    date = date,
                    now = now,
                )
            }
        }
        runBlocking {
            assertEquals(0, db.transactionDao().count())
            assertEquals(0, db.debtPaymentDao().count())
        }
    }
}
