package id.kalupi.debts

import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.DebtRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.domain.debt.DebtProjector
import id.kalupi.model.Debt
import id.kalupi.model.Money
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebtsViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var debtRepository: DebtRepository
    private lateinit var viewModel: DebtsViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        debtRepository = DebtRepository(
            db.debtDao(),
            db.debtPaymentDao(),
            TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao()),
            db,
        )
        viewModel = DebtsViewModel(debtRepository, AccountRepository(db.accountDao()))
    }

    @After fun tearDown() {
        viewModel.close()
        db.close()
    }

    private suspend fun card(opening: Money = Money.ofPesos(500)) {
        db.accountDao().insert(
            AccountEntity("card", "Card", "CREDIT_LINE", opening.centavos, "debt-card", archived = false),
        )
    }

    private fun terms(rate: Int? = 1200, minimum: Money? = Money.ofPesos(500)) = Debt(
        id = "debt-card", name = "Card", isCreditLine = true, openingBalance = null,
        annualRate = rate, termPeriods = null, fixedPayment = null,
        minimumPayment = minimum, dueDay = 15,
    )

    private suspend fun await(predicate: (DebtsUiState) -> Boolean): DebtsUiState =
        withTimeout(15_000) { viewModel.state.first(predicate) }

    @Test fun `a card without a debt row still lists and asks for terms`() = runBlocking {
        card()
        // Balance arrives on a later emission than the account row, so wait for it too.
        val state = await { it.creditLines.singleOrNull()?.balance == Money.ofPesos(500) }
        val row = state.creditLines.single()
        assertTrue(row.needsTerms)
        assertNull(row.debt)
        assertNull(row.projection)
        assertEquals(Money.ofPesos(500), row.balance)
    }

    @Test fun `terms give the card a projection`() = runBlocking {
        card()
        debtRepository.add(terms())
        val state = await { it.creditLines.singleOrNull()?.projection != null }
        val row = state.creditLines.single()
        assertFalse(row.needsTerms)
        assertNotNull(row.projection)
        assertEquals(Money.ofPesos(500), row.debt?.minimumPayment)
    }

    @Test fun `a term loan shows its opening balance and projection`() = runBlocking {
        debtRepository.add(
            Debt(
                id = "loan", name = "Salary loan", isCreditLine = false,
                openingBalance = Money.ofPesos(120_000), annualRate = 1200, termPeriods = 24,
                fixedPayment = Money.ofPesos(5_658), minimumPayment = null, dueDay = 30,
            ),
        )
        val state = await { it.termLoans.isNotEmpty() }
        val row = state.termLoans.single()
        assertEquals(Money.ofPesos(120_000), row.balance)
        assertNotNull(row.projection)
    }

    @Test fun `a card that owes money still gets a projection`() = runBlocking {
        // A credit line that owes has a NEGATIVE signed balance.
        card(opening = Money.ofPesos(-500))
        debtRepository.add(terms())
        val state = await { it.creditLines.singleOrNull()?.projection != null }
        val row = state.creditLines.single()
        assertEquals(Money.ofPesos(-500), row.balance)
        assertNotNull(row.projection)
    }

    @Test fun `an unpayable card is flagged`() = runBlocking {
        card()
        // ₱500 at 12% accrues ₱5 of interest a month; ₱1 never covers it.
        debtRepository.add(terms(rate = 1200, minimum = Money.ofPesos(1)))
        val state = await { it.creditLines.singleOrNull()?.projection != null }
        assertEquals(DebtProjector.UNPAYABLE, state.creditLines.single().projection!!.monthsToClear)
    }
}
