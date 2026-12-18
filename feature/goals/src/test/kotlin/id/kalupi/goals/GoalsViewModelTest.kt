package id.kalupi.goals

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GoalsViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var budgetRepository: BudgetRepository
    private lateinit var periodRepository: PeriodRepository
    private val viewModels = mutableListOf<GoalsViewModel>()

    private val today: LocalDate = LocalDate.of(2026, 12, 18)
    private val semiMonthly = PaySchedule(
        id = "semi-monthly",
        frequency = PayFrequency.SEMI_MONTHLY,
        anchorDay1 = 15,
        anchorDay2 = 30,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        budgetRepository = BudgetRepository(
            db.accountDao(), db.transactionDao(), db.categoryDao(), db.allocationDao(), db.payScheduleDao(),
            today = { today },
        )
        periodRepository = PeriodRepository(db)
    }

    @After fun tearDown() {
        viewModels.forEach { it.close() }
        db.close()
    }

    private suspend fun openPeriod(): String =
        periodRepository.ensureOpenPeriod(semiMonthly, today).id

    private suspend fun goal(id: String, target: Money, targetDate: LocalDate): Category {
        val category = Category(
            id = id,
            name = id,
            envelopeType = EnvelopeType.GOAL,
            group = "Goals",
            rolloverEnabled = false,
            archived = false,
            goalTarget = target,
            goalDate = targetDate,
        )
        budgetRepository.addCategory(category)
        return category
    }

    private suspend fun goalsViewModel(isIrregular: Boolean = false): GoalsViewModel {
        val vm = GoalsViewModel(
            budgetRepository = budgetRepository,
            periodRepository = periodRepository,
            isIrregular = isIrregular,
            today = { today },
        )
        viewModels += vm
        return vm
    }

    private suspend fun GoalsViewModel.awaitRow(id: String): GoalRow =
        withTimeout(15_000) { state.first { s -> s.rows.any { it.category.id == id } } }
            .rows.single { it.category.id == id }

    @Test fun `a goal row carries its target, available and pace`() = runBlocking {
        val periodId = openPeriod()
        goal("car", Money.ofPesos(10_000), today.plusDays(30))
        budgetRepository.addAllocation(Allocation("car", periodId, Money.ofPesos(2_000)), openPeriodId = periodId)

        val row = goalsViewModel().awaitRow("car")
        assertEquals(Money.ofPesos(10_000), row.target)
        assertEquals(Money.ofPesos(2_000), row.available)
        // ₱8,000 over the periods left: two 15-day periods in 30 days is not exact, so only sign is pinned.
        assertTrue(row.paceRequiredPerPeriod > Money.ZERO)
    }

    @Test fun `a past target date is flagged`() = runBlocking {
        openPeriod()
        goal("car", Money.ofPesos(10_000), today.minusDays(5))

        val row = goalsViewModel().awaitRow("car")
        assertEquals(false, row.paceOnTrack)
        assertTrue(row.paceText.orEmpty().startsWith("behind"))
    }

    @Test fun `irregular mode uses the trailing rate`() = runBlocking {
        openPeriod()
        db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 0, null, archived = false))
        db.categoryDao().insert(
            CategoryEntity(
                id = "food", name = "Food", envelopeType = "SPENDABLE", group = "Essentials",
                rolloverEnabled = false, archived = false, goalTargetCentavos = null, goalDate = null,
            ),
        )
        // Last-30-day spend drives the irregular contribution rate.
        db.transactionDao().insert(
            TransactionEntity(
                id = "t1", accountId = "bank", kind = TransactionKind.EXPENSE.name,
                amountCentavos = 90_000, date = today.minusDays(10).toString(), categoryId = "food",
                transferGroupId = null, payee = "", note = null,
                createdAt = Instant.parse("2026-12-08T10:00:00Z").toString(),
            ),
        )
        goal("car", Money.ofPesos(10_000), today.plusDays(30))

        val regular = goalsViewModel(isIrregular = false).awaitRow("car")
        val irregular = goalsViewModel(isIrregular = true).awaitRow("car")
        // The required rate ignores the trailing rate; the projected completion does not.
        assertEquals(regular.paceRequiredPerPeriod, irregular.paceRequiredPerPeriod)
        assertNotEquals(regular.paceCompletion, irregular.paceCompletion)
    }

    @Test fun `updateGoal persists the new target and date`() = runBlocking {
        openPeriod()
        goal("car", Money.ofPesos(10_000), today.plusDays(30))
        val vm = goalsViewModel()
        val row = vm.awaitRow("car")

        assertTrue(vm.updateGoal(row.category, Money.ofPesos(20_000), today.plusDays(60)).isSuccess)
        val saved = db.categoryDao().all().single { it.id == "car" }
        assertEquals(2_000_000L, saved.goalTargetCentavos)
        assertEquals(today.plusDays(60).toString(), saved.goalDate)
    }
}
