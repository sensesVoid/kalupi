package id.kalupi.budgets

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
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
class PlanActionsTest {

    private val databases = mutableListOf<KalupiDatabase>()
    private val viewModels = mutableListOf<PlanViewModel>()
    private lateinit var transactionRepository: TransactionRepository

    private val semiMonthly = PaySchedule(
        id = "semi-monthly",
        frequency = PayFrequency.SEMI_MONTHLY,
        anchorDay1 = 15,
        anchorDay2 = 30,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    @After fun tearDown() {
        viewModels.forEach { it.close() }
        databases.forEach { it.close() }
    }

    private fun spendable(id: String): Category = Category(
        id = id,
        name = id,
        envelopeType = EnvelopeType.SPENDABLE,
        group = "Essentials",
        rolloverEnabled = false,
        archived = false,
        goalTarget = null,
        goalDate = null,
    )

    private suspend fun planViewModel(): PlanViewModel {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        databases += database
        database.accountDao().insert(
            AccountEntity(
                id = "bank",
                name = "Bank",
                type = "BANK",
                openingBalanceCentavos = Money.ofPesos(1000).centavos,
                debtId = null,
                archived = false,
            ),
        )
        val budgetRepository = BudgetRepository(
            database.accountDao(),
            database.transactionDao(),
            database.categoryDao(),
            database.allocationDao(),
            database.payScheduleDao(),
        )
        budgetRepository.addCategory(spendable("food"))
        budgetRepository.addCategory(spendable("rent"))
        transactionRepository = TransactionRepository(
            database.transactionDao(),
            database.accountDao(),
            database.categoryDao(),
        )
        val vm = PlanViewModel(
            periodRepository = PeriodRepository(database),
            budgetRepository = budgetRepository,
            today = { LocalDate.of(2026, 12, 20) },
        )
        viewModels += vm
        vm.ensurePeriod(semiMonthly)
        withTimeout(15_000) {
            vm.state.first { state ->
                state.openPeriod != null &&
                    state.groups.flatMap { it.rows }.map { it.category.id }.containsAll(listOf("food", "rent"))
            }
        }
        return vm
    }

    private suspend fun available(vm: PlanViewModel, id: String): Money =
        withTimeout(15_000) { vm.state.first { it.groups.flatMap { group -> group.rows }.any { row -> row.category.id == id } } }
            .groups.flatMap { it.rows }.single { it.category.id == id }.available

    private fun anExpense(categoryId: String, amount: Money): Transaction = Transaction(
        id = "tx-$categoryId-${amount.centavos}",
        accountId = "bank",
        kind = TransactionKind.EXPENSE,
        amount = amount,
        date = LocalDate.of(2026, 12, 18),
        categoryId = categoryId,
        transferGroupId = null,
        payee = "",
        note = null,
        createdAt = Instant.parse("2026-12-18T10:00:00Z"),
    )

    @Test fun `covering an overspend zeroes it and debits the source`() = runBlocking {
        val vm = planViewModel()
        assertTrue(vm.assign("food", Money.ofPesos(500)).isSuccess)
        transactionRepository.add(anExpense(categoryId = "food", amount = Money.ofPesos(800)))
        withTimeout(15_000) {
            vm.state.first {
                it.groups.flatMap { group -> group.rows }.singleOrNull { row -> row.category.id == "food" }?.available ==
                    Money.ofPesos(-300)
            }
        }
        assertEquals(Money.ofPesos(-300), available(vm, "food"))
        assertTrue(vm.resolveOverspend("food", from = "rent").isSuccess)
        withTimeout(15_000) {
            vm.state.first { state ->
                val rows = state.groups.flatMap { it.rows }
                rows.singleOrNull { it.category.id == "food" }?.available == Money.ZERO &&
                    rows.singleOrNull { it.category.id == "rent" }?.available == Money.ofPesos(-300)
            }
        }
        assertEquals(Money.ZERO, available(vm, "food"))
        assertEquals(Money.ofPesos(-300), available(vm, "rent"))
    }

    @Test fun `a move with an unknown envelope fails`() = runBlocking {
        assertTrue(planViewModel().move("food", "ghost", Money.ofPesos(1)).isFailure)
    }

    @Test fun `closing advances the open period`() = runBlocking {
        val vm = planViewModel()
        val before = withTimeout(15_000) { vm.state.first { it.openPeriod != null } }.openPeriod!!
        assertTrue(vm.closePeriod(semiMonthly).isSuccess)
        val after = withTimeout(15_000) {
            vm.state.first { it.openPeriod != null && it.openPeriod!!.start.isAfter(before.start) }
        }
        assertTrue(after.openPeriod!!.start.isAfter(before.start))
    }
}
