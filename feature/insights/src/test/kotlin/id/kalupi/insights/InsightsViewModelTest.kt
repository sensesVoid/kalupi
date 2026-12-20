package id.kalupi.insights

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.DebtRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.Debt
import id.kalupi.model.DebtPayment
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InsightsViewModelTest {

    private val databases = mutableListOf<KalupiDatabase>()
    private val scopes = mutableListOf<CoroutineScope>()
    private lateinit var budget: BudgetRepository
    private lateinit var transactions: TransactionRepository
    private lateinit var periods: PeriodRepository
    private lateinit var debts: DebtRepository
    private var txCounter = 0

    private val today: LocalDate = LocalDate.of(2026, 12, 20)

    private val schedule = PaySchedule(
        id = "semi-monthly",
        frequency = PayFrequency.SEMI_MONTHLY,
        anchorDay1 = 15,
        anchorDay2 = 30,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    @After fun tearDown() {
        scopes.forEach { it.cancel() }
        databases.forEach { it.close() }
    }

    private fun newDatabase() {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        databases += db
        budget = BudgetRepository(
            db.accountDao(),
            db.transactionDao(),
            db.categoryDao(),
            db.allocationDao(),
            db.payScheduleDao(),
        )
        transactions = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
        periods = PeriodRepository(db)
        debts = DebtRepository(db.debtDao(), db.debtPaymentDao(), transactions, db)
        txCounter = 0
    }

    private suspend fun seedBank(openingPesos: Long) {
        val db = databases.last()
        db.accountDao().insert(
            AccountEntity(
                id = "bank",
                name = "Bank",
                type = "BANK",
                openingBalanceCentavos = Money.ofPesos(openingPesos).centavos,
                debtId = null,
                archived = false,
            ),
        )
        budget.addPaySchedule(schedule)
    }

    private suspend fun category(id: String, name: String, type: EnvelopeType) {
        budget.addCategory(
            Category(
                id = id,
                name = name,
                envelopeType = type,
                group = "Essentials",
                rolloverEnabled = false,
                archived = false,
                goalTarget = null,
                goalDate = null,
            ),
        )
    }

    private suspend fun allocate(categoryId: String, pesos: Long) {
        val period = periods.ensureOpenPeriod(schedule, today)
        budget.addAllocation(
            Allocation(categoryId, period.id, Money.ofPesos(pesos)),
            openPeriodId = period.id,
        )
    }

    private suspend fun addTx(kind: TransactionKind, pesos: Long, date: LocalDate, categoryId: String? = null) {
        txCounter++
        transactions.add(
            Transaction(
                id = "tx-$txCounter",
                accountId = "bank",
                kind = kind,
                amount = Money.ofPesos(pesos),
                date = date,
                categoryId = categoryId,
                transferGroupId = null,
                payee = "Payee $txCounter",
                note = null,
                createdAt = Instant.ofEpochSecond(1_700_000_000L + txCounter),
            ),
        )
    }

    private fun viewModel(): InsightsViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        return InsightsViewModel(
            budgetRepository = budget,
            transactionRepository = transactions,
            periodRepository = periods,
            debtRepository = debts,
            clock = { today },
            scope = scope,
        )
    }

    private suspend fun awaitState(
        viewModel: InsightsViewModel,
        predicate: (InsightsUiState) -> Boolean,
    ): InsightsUiState = withTimeout(15_000) { viewModel.state.first(predicate) }

    @Test fun `a seeded database maps to spendable, income and expense points and the debt point`() = runBlocking {
        newDatabase()
        seedBank(50_000)
        category("food", "Food", EnvelopeType.SPENDABLE)
        category("rent", "Rent", EnvelopeType.RESERVED)
        allocate("food", 5_000)
        allocate("rent", 9_000)
        addTx(TransactionKind.INCOME, 30_000, LocalDate.of(2026, 11, 5))
        addTx(TransactionKind.EXPENSE, 1_000, LocalDate.of(2026, 12, 2), "food")
        debts.add(
            Debt(
                id = "loan",
                name = "Salary loan",
                isCreditLine = false,
                openingBalance = Money.ofPesos(24_000),
                annualRate = 1200,
                termPeriods = 24,
                fixedPayment = Money.ofPesos(1_200),
                minimumPayment = null,
                dueDay = 15,
            ),
        )
        debts.recordPayment(
            DebtPayment(
                id = "payment-1",
                debtId = "loan",
                amount = Money.ofPesos(1_200),
                principal = Money.ofPesos(1_000),
                interest = Money.ofPesos(200),
                date = LocalDate.of(2026, 11, 10),
                transactionId = "tx-3",
            ),
        )

        val state = awaitState(viewModel()) { !it.empty }

        // Only SPENDABLE envelopes count: food is 5,000 assigned - 1,000 spent, rent is reserved.
        assertEquals(Money.ofPesos(4_000), state.spendable)
        assertEquals(Money.ofPesos(30_000), state.income)
        assertEquals(Money.ofPesos(1_000), state.expense)
        assertEquals(4, state.incomeVsExpense.size)
        assertEquals("2026-09", state.incomeVsExpense.first().label)
        assertEquals("2026-12", state.incomeVsExpense.last().label)
        assertEquals(Money.ofPesos(30_000), state.incomeVsExpense[2].income)
        assertEquals(Money.ofPesos(1_000), state.incomeVsExpense[3].expense)
        assertEquals(Money.ofPesos(24_000), state.debtOverTime.first().debt)
        assertEquals(Money.ofPesos(23_000), state.debtOverTime[2].debt)
        assertEquals(Money.ofPesos(23_000), state.debtOverTime.last().debt)
    }

    @Test fun `an empty database is an empty state, not a crash`() = runBlocking {
        newDatabase()

        val state = awaitState(viewModel()) { it.empty }

        assertEquals(Money.ZERO, state.spendable)
        assertEquals(Money.ZERO, state.income)
        assertEquals(Money.ZERO, state.expense)
        assertTrue(state.insights.isEmpty())
        assertTrue(state.incomeVsExpense.isEmpty())
        assertTrue(state.debtOverTime.isEmpty())
    }

    @Test fun `a reserved envelope overspent still surfaces while spendable excludes it`() = runBlocking {
        newDatabase()
        seedBank(50_000)
        category("food", "Food", EnvelopeType.SPENDABLE)
        category("rent", "Rent", EnvelopeType.RESERVED)
        allocate("food", 5_000)
        allocate("rent", 100)
        addTx(TransactionKind.EXPENSE, 300, LocalDate.of(2026, 12, 2), "rent")

        val state = awaitState(viewModel()) { !it.empty }

        assertEquals(Money.ofPesos(5_000), state.spendable)
        assertTrue(state.insights.any { it.id == "overspend:rent" })
    }

    @Test fun `insights are ordered by the SPEC rule order when several fire`() = runBlocking {
        newDatabase()
        seedBank(50_000)
        category("food", "Food", EnvelopeType.SPENDABLE)
        category("fun", "Fun", EnvelopeType.SPENDABLE)
        allocate("food", 500)
        allocate("fun", 5_000)
        addTx(TransactionKind.INCOME, 20_000, LocalDate.of(2026, 11, 5))
        addTx(TransactionKind.EXPENSE, 1_000, LocalDate.of(2026, 9, 10), "food")
        addTx(TransactionKind.EXPENSE, 1_000, LocalDate.of(2026, 10, 10), "food")
        addTx(TransactionKind.EXPENSE, 1_000, LocalDate.of(2026, 11, 10), "food")
        addTx(TransactionKind.EXPENSE, 1_600, LocalDate.of(2026, 12, 2), "food")
        debts.add(
            Debt(
                id = "card",
                name = "Card",
                isCreditLine = true,
                openingBalance = null,
                annualRate = 2999,
                termPeriods = null,
                fixedPayment = null,
                minimumPayment = Money.ofPesos(10_000),
                dueDay = 25,
            ),
        )

        val state = awaitState(viewModel()) { it.insights.size == 3 }

        assertEquals(
            listOf("payday-crunch", "category-drift:food", "overspend:food"),
            state.insights.map { it.id },
        )
    }
}
