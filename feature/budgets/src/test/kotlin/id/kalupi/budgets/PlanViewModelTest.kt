package id.kalupi.budgets

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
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
class PlanViewModelTest {

    private val databases = mutableListOf<KalupiDatabase>()
    private val viewModels = mutableListOf<PlanViewModel>()
    private lateinit var budgetRepository: BudgetRepository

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

    private fun goal(id: String): Category = Category(
        id = id,
        name = id,
        envelopeType = EnvelopeType.GOAL,
        group = "Goals",
        rolloverEnabled = false,
        archived = false,
        goalTarget = Money.ofPesos(10_000),
        goalDate = LocalDate.of(2027, 12, 31),
    )

    // Seeds one BANK account and the "food" spendable category, so a single-group
    // state is the baseline for the assign tests.
    private suspend fun planViewModel(
        opening: Money = Money.ofPesos(1000),
        periods: Boolean = true,
    ): PlanViewModel {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        databases += database
        database.accountDao().insert(
            AccountEntity(
                id = "bank",
                name = "Bank",
                type = "BANK",
                openingBalanceCentavos = opening.centavos,
                debtId = null,
                archived = false,
            ),
        )
        budgetRepository = BudgetRepository(
            database.accountDao(),
            database.transactionDao(),
            database.categoryDao(),
            database.allocationDao(),
            database.payScheduleDao(),
        )
        budgetRepository.addCategory(spendable("food"))
        val vm = PlanViewModel(
            periodRepository = PeriodRepository(database),
            budgetRepository = budgetRepository,
            today = { LocalDate.of(2026, 12, 20) },
        )
        viewModels += vm
        if (periods) {
            vm.ensurePeriod(semiMonthly)
            withTimeout(15_000) { vm.state.first { it.openPeriod != null } }
        }
        return vm
    }

    private suspend fun awaitState(vm: PlanViewModel, predicate: (PlanUiState) -> Boolean): PlanUiState =
        withTimeout(15_000) { vm.state.first(predicate) }

    @Test fun `envelopes are grouped by type with their totals`() = runBlocking {
        val vm = planViewModel()
        budgetRepository.addCategory(goal("car"))
        val groups = awaitState(vm) {
            it.openPeriod != null &&
                it.groups.map { group -> group.type } == listOf(EnvelopeType.SPENDABLE, EnvelopeType.GOAL)
        }.groups
        assertEquals(listOf(EnvelopeType.SPENDABLE, EnvelopeType.GOAL), groups.map { it.type })
        assertEquals(Money.ZERO, groups.first().total)
    }

    @Test fun `assigning moves money from ready to assign into the envelope`() = runBlocking {
        val vm = planViewModel()
        val before = awaitState(vm) { it.openPeriod != null }.readyToAssign
        assertTrue(vm.assign("food", Money.ofPesos(300)).isSuccess)
        val after = awaitState(vm) {
            it.readyToAssign == before - Money.ofPesos(300) &&
                it.groups.singleOrNull()?.rows?.singleOrNull()?.available == Money.ofPesos(300)
        }
        assertEquals(before - Money.ofPesos(300), after.readyToAssign)
        assertEquals(Money.ofPesos(300), after.groups.single().rows.single().available)
        // The progress denominator must be the real allocation, not a constant.
        assertEquals(Money.ofPesos(300), after.groups.single().rows.single().assigned)
    }

    @Test fun `over assigning is allowed and drives ready to assign negative`() = runBlocking {
        val vm = planViewModel(opening = Money.ofPesos(100))
        assertTrue(vm.assign("food", Money.ofPesos(150)).isSuccess)
        assertTrue(awaitState(vm) { it.readyToAssign.isNegative() }.readyToAssign.isNegative())
    }

    @Test fun `assigning with no open period fails`() = runBlocking {
        val vm = planViewModel(periods = false)
        assertTrue(vm.assign("food", Money.ofPesos(10)).isFailure)
    }

    @Test fun `assigning a negative amount unassigns from the envelope`() = runBlocking {
        val vm = planViewModel()
        assertTrue(vm.assign("food", Money.ofPesos(300)).isSuccess)
        awaitState(vm) { it.groups.singleOrNull()?.rows?.singleOrNull()?.available == Money.ofPesos(300) }
        assertTrue(vm.assign("food", Money.ofPesos(-200)).isSuccess)
        val after = awaitState(vm) {
            it.groups.singleOrNull()?.rows?.singleOrNull()?.available == Money.ofPesos(100) &&
                it.readyToAssign == Money.ofPesos(900)
        }
        assertEquals(Money.ofPesos(100), after.groups.single().rows.single().available)
        assertEquals(Money.ofPesos(900), after.readyToAssign)
    }
}
