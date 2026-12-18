package id.kalupi.dashboard

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.data.HomeState
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeViewModelTest {

    private val databases = mutableListOf<KalupiDatabase>()
    private val viewModels = mutableListOf<HomeViewModel>()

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

    private fun goal(name: String, date: LocalDate): Category = Category(
        id = name,
        name = name,
        envelopeType = EnvelopeType.GOAL,
        group = "Goals",
        rolloverEnabled = false,
        archived = false,
        goalTarget = Money.ofPesos(1000),
        goalDate = date,
    )

    private fun expense(id: String, categoryId: String, amount: Money, date: LocalDate): Transaction = Transaction(
        id = id,
        accountId = "bank",
        kind = TransactionKind.EXPENSE,
        amount = amount,
        date = date,
        categoryId = categoryId,
        transferGroupId = null,
        payee = "",
        note = null,
        createdAt = Instant.parse("2026-12-16T10:00:00Z"),
    )

    // `opening` is the intended balance after the seeded expenses, so the account and the
    // food allocation are grossed up by the spend seeded below.
    private suspend fun homeViewModel(
        opening: Money = Money.ZERO,
        nextPayday: LocalDate? = null,
        overAssigned: Boolean = false,
        irregular: Boolean = false,
        spentLast30Days: Money = Money.ZERO,
        overspent: Map<String, Money> = emptyMap(),
        goals: List<Pair<String, LocalDate>> = emptyList(),
    ): HomeViewModel {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        databases += database
        val overspentTotal = overspent.values.fold(Money.ZERO) { total, amount -> total + (-amount) }
        database.accountDao().insert(
            AccountEntity(
                id = "bank",
                name = "Bank",
                type = "BANK",
                openingBalanceCentavos = (opening + spentLast30Days + overspentTotal).centavos,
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
            today = { TODAY },
        )
        val transactionRepository = TransactionRepository(
            database.transactionDao(),
            database.accountDao(),
            database.categoryDao(),
        )
        budgetRepository.addCategory(spendable("food"))
        overspent.keys.filter { it != "food" }.forEach { budgetRepository.addCategory(spendable(it)) }
        goals.forEach { (name, date) -> budgetRepository.addCategory(goal(name, date)) }
        if (nextPayday != null) {
            budgetRepository.addPaySchedule(
                PaySchedule(
                    id = "schedule",
                    frequency = PayFrequency.MONTHLY,
                    anchorDay1 = nextPayday.dayOfMonth,
                    anchorDay2 = null,
                    effectiveFrom = LocalDate.of(2026, 1, 1),
                ),
            )
        }
        val foodAllocation = when {
            overAssigned -> opening + spentLast30Days + Money.ofPesos(100)
            (opening + spentLast30Days).isNegative() -> Money.ZERO
            else -> opening + spentLast30Days
        }
        database.allocationDao().upsert(AllocationEntity("food", "2026-12-15", foodAllocation.centavos))
        if (!spentLast30Days.isZero()) {
            transactionRepository.add(expense("tx-spent", "food", spentLast30Days, TODAY.minusDays(10)))
        }
        overspent.forEach { (name, amount) ->
            transactionRepository.add(expense("tx-over-$name", name, -amount, TODAY.minusDays(1)))
        }
        val vm = HomeViewModel(budgetRepository, isIrregular = irregular, today = { TODAY })
        viewModels += vm
        return vm
    }

    private suspend fun awaitState(vm: HomeViewModel, predicate: (HomeUiState) -> Boolean): HomeUiState =
        withTimeout(15_000) { vm.state.first(predicate) }

    @Test fun `normal shows safe to spend and the payday`() = runBlocking {
        val vm = homeViewModel(opening = Money.ofPesos(1000), nextPayday = LocalDate.of(2026, 12, 30))
        val ui = awaitState(vm) { it.heroCaption == "until payday Dec 30" }
        assertEquals(HomeState.NORMAL, ui.state)
        assertEquals("Safe to spend", ui.heroLabel)
        assertEquals(Money.ofPesos(1000), ui.heroAmount)
        assertEquals("until payday Dec 30", ui.heroCaption)
    }

    @Test fun `deficit shows the shortfall as a positive figure`() = runBlocking {
        val vm = homeViewModel(opening = Money.ofPesos(-2000))
        val ui = awaitState(vm) { it.state == HomeState.DEFICIT }
        assertEquals(HomeState.DEFICIT, ui.state)
        assertEquals("You're behind", ui.heroLabel)
        assertEquals(Money.ofPesos(2000), ui.heroAmount)
        assertEquals("You're ₱2,000.00 behind", ui.banner)
        assertEquals("Create a payoff envelope", ui.bannerAction)
    }

    @Test fun `over assigned wins over normal and loses to deficit`() = runBlocking {
        val overAssigned = awaitState(
            homeViewModel(opening = Money.ofPesos(100), overAssigned = true),
        ) { it.state == HomeState.OVER_ASSIGNED }
        assertEquals(HomeState.OVER_ASSIGNED, overAssigned.state)
        assertEquals(Money.ofPesos(100), overAssigned.heroAmount)
        assertEquals("You've assigned ₱100.00 more than you have", overAssigned.banner)
        assertEquals("Unassign", overAssigned.bannerAction)
        val deficit = awaitState(
            homeViewModel(opening = Money.ofPesos(-100), overAssigned = true),
        ) { it.state == HomeState.DEFICIT }
        assertEquals(HomeState.DEFICIT, deficit.state)
    }

    @Test fun `irregular mode shows a runway and never a payday`() = runBlocking {
        val vm = homeViewModel(opening = Money.ofPesos(3000), irregular = true, spentLast30Days = Money.ofPesos(3000))
        val ui = awaitState(vm) { it.heroCaption?.contains("runway") == true }
        assertEquals(Money.ofPesos(3000), ui.heroAmount)
        assertEquals("₱3,000.00 left · 30 day runway", ui.heroCaption)
    }

    @Test fun `the teaser names the most negative envelope`() = runBlocking {
        val vm = homeViewModel(overspent = mapOf("food" to Money.ofPesos(-412), "rent" to Money.ofPesos(-50)))
        val ui = awaitState(vm) { it.teaser != null }
        assertEquals("food is ₱412.00 over", ui.teaser)
    }

    @Test fun `obligations are the two nearest goal dates`() = runBlocking {
        val vm = homeViewModel(
            goals = listOf(
                "car" to LocalDate.of(2027, 3, 1),
                "laptop" to LocalDate.of(2026, 12, 20),
                "trip" to LocalDate.of(2027, 6, 1),
            ),
        )
        val ui = awaitState(vm) { it.obligations.size == 2 }
        assertEquals(listOf("laptop", "car"), ui.obligations.map { it.label })
        assertEquals(Money.ofPesos(1000), ui.obligations.first().remaining)
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 16)
    }
}
