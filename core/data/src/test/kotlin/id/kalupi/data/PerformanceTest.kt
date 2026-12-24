package id.kalupi.data

import androidx.room.Room
import androidx.room.withTransaction
import id.kalupi.data.mapper.toEntity
import id.kalupi.database.KalupiDatabase
import id.kalupi.domain.insight.FinancialSnapshotBuilder
import id.kalupi.domain.insight.TransactionAggregates
import id.kalupi.domain.schedule.DefaultPayScheduleCalculator
import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Allocation
import id.kalupi.model.BudgetPeriod
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Marker for the "slow" tag. No CI exclusion is configured (plan Task 6): the test runs in
// the normal suite, prints its measurements and fails only past the spec §16 bar.
interface Slow

private const val TRANSACTION_COUNT = 100_000
private const val PERIOD_MONTHS = 24
private const val HOME_BAR_MS = 300.0
private const val ACTIVITY_BAR_MS = 300.0
private const val PLAN_BAR_MS = 300.0
private const val INSIGHTS_BAR_MS = 500.0
private const val ACTIVITY_PAGE_SIZE = 50

private val TODAY: LocalDate = LocalDate.of(2026, 12, 16)
private val SCHEDULE = PaySchedule(
    id = "schedule-semimonthly",
    frequency = PayFrequency.SEMI_MONTHLY,
    anchorDay1 = 15,
    anchorDay2 = 30,
    effectiveFrom = LocalDate.of(2025, 1, 1),
)

// R3 (as in RepositoryTest): Robolectric JUnit 4 bridged onto JUnit Platform, Jupiter
// assertions, runBlocking because Room dispatches queries to its own executor.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PerformanceTest {

    private lateinit var db: KalupiDatabase
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var budgetRepository: BudgetRepository
    private lateinit var periodRepository: PeriodRepository

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
        budgetRepository = BudgetRepository(
            accountDao = db.accountDao(),
            transactionDao = db.transactionDao(),
            categoryDao = db.categoryDao(),
            allocationDao = db.allocationDao(),
            payScheduleDao = db.payScheduleDao(),
            today = { TODAY },
        )
        periodRepository = PeriodRepository(db)

        val account = Account(
            id = "cash",
            name = "Cash",
            type = AccountType.CASH,
            openingBalance = Money.ZERO,
            debtId = null,
            archived = false,
        )
        val categories = listOf(
            Category("food", "Food", EnvelopeType.SPENDABLE, "needs", false, false, null, null),
            Category("bills", "Bills", EnvelopeType.RESERVED, "needs", true, false, null, null),
            Category(
                "savings", "Savings", EnvelopeType.GOAL, "goals", false, false,
                Money.ofCentavos(10_000_000), LocalDate.of(2027, 12, 31),
            ),
            Category("fun", "Fun", EnvelopeType.SPENDABLE, "wants", false, false, null, null),
        )
        val periods = buildPeriods()
        val allocations = periods.flatMap { period ->
            categories.map { category ->
                Allocation(
                    categoryId = category.id,
                    periodId = period.id,
                    assigned = when (category.id) {
                        "food" -> Money.ofPesos(2_000)
                        "bills" -> Money.ofPesos(1_000)
                        "savings" -> Money.ofPesos(500)
                        else -> Money.ofPesos(300)
                    },
                )
            }
        }

        db.withTransaction {
            db.accountDao().insert(account.toEntity())
            categories.forEach { db.categoryDao().insert(it.toEntity()) }
            db.payScheduleDao().insert(SCHEDULE.toEntity())
            periods.forEach { db.budgetPeriodDao().insert(it.toEntity()) }
            db.allocationDao().insertAll(allocations.map { it.toEntity() })
            generateTransactions().chunked(1_000).forEach { chunk ->
                db.transactionDao().insertAll(chunk.map { it.toEntity() })
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    // One test so the expensive 100k setup runs once; every bar is asserted separately.
    @Test
    @org.junit.experimental.categories.Category(Slow::class)
    fun `100k transactions stay within performance bars`() = runBlocking {
        assertEquals(TRANSACTION_COUNT, db.transactionDao().count(), "generated dataset must hold 100k rows")

        // Warm-up: the first touch on the JVM pays Robolectric/Room class loading and JIT.
        budgetRepository.observeHome().first()
        budgetRepository.observeEnvelopes().first()
        transactionRepository.page(cursor = null, limit = ACTIVITY_PAGE_SIZE)
        insightsSnapshot()

        val homeMs = measure("home query + snapshot") {
            budgetRepository.observeHome().first()
        }
        val activityMs = measure("activity first page (50)") {
            transactionRepository.page(cursor = null, limit = ACTIVITY_PAGE_SIZE)
        }
        val planMs = measure("plan envelopes") {
            budgetRepository.observeEnvelopes().first()
        }
        val openPeriodMs = measure("plan open period") {
            periodRepository.observeOpenPeriod().first()
        }
        val insightsMs = measure("insights snapshot + charts") {
            insightsSnapshot()
        }

        println(
            "[perf] home=${homeMs}ms activity=${activityMs}ms plan=${planMs}ms " +
                "openPeriod=${openPeriodMs}ms insights=${insightsMs}ms",
        )

        assertTrue(homeMs < HOME_BAR_MS, "home query path took ${homeMs}ms (bar ${HOME_BAR_MS}ms)")
        assertTrue(activityMs < ACTIVITY_BAR_MS, "activity page took ${activityMs}ms (bar ${ACTIVITY_BAR_MS}ms)")
        assertTrue(planMs < PLAN_BAR_MS, "plan query took ${planMs}ms (bar ${PLAN_BAR_MS}ms)")
        assertTrue(openPeriodMs < PLAN_BAR_MS, "open period query took ${openPeriodMs}ms (bar ${PLAN_BAR_MS}ms)")
        assertTrue(insightsMs < INSIGHTS_BAR_MS, "insights snapshot path took ${insightsMs}ms (bar ${INSIGHTS_BAR_MS}ms)")
    }

    // Mirrors the repository reads + domain build the Insights screen performs, without the
    // ViewModel/UI: envelope totals, grouped transaction aggregates, snapshot and chart points.
    private suspend fun insightsSnapshot() {
        val months = FinancialSnapshotBuilder.historyMonths(TODAY)
        val totals = transactionRepository.observeInsightTotals(
            trailingFrom = FinancialSnapshotBuilder.trailingWindowStart(TODAY),
            trailingTo = TODAY,
        ).first()
        val monthly = transactionRepository.observeMonthlyTotals(
            from = months.first().atDay(1),
            until = months.last().plusMonths(1).atDay(1),
        ).first()
        val categoryIds = transactionRepository.observeUsedCategoryIds().first()
        val envelopeRows = budgetRepository.observeEnvelopes().first()
        val monthlyExpense = monthly
            .filter { it.kind == TransactionKind.EXPENSE && it.categoryId != null }
            .groupBy({ requireNotNull(it.categoryId) }, { it })
            .mapValues { (_, rows) -> rows.associate { it.month to it.amount } }
        val snapshot = FinancialSnapshotBuilder.buildFromAggregates(
            aggregates = TransactionAggregates(
                income = totals.income,
                expense = totals.expense,
                trailingExpense = totals.trailingExpense,
                categoryIds = categoryIds,
                monthlyExpenseByEnvelope = monthlyExpense,
            ),
            envelopeBalances = envelopeRows.associate { it.category.id to it.available },
            envelopeNames = envelopeRows.associate { it.category.id to it.category.name },
            obligations = emptyList(),
            today = TODAY,
            nextPayday = DefaultPayScheduleCalculator(SCHEDULE).nextPayday(TODAY),
            envelopeTypes = envelopeRows.associate { it.category.id to it.category.envelopeType },
        )
        val points = months.map { month ->
            val income = monthly
                .filter { it.kind == TransactionKind.INCOME && it.month == month }
                .fold(Money.ZERO) { acc, row -> acc + row.amount }
            val expense = monthly
                .filter { it.kind == TransactionKind.EXPENSE && it.month == month }
                .fold(Money.ZERO) { acc, row -> acc + row.amount }
            income to expense
        }
        check(snapshot.envelopes.isNotEmpty())
        check(points.size == months.size)
    }

    private fun buildPeriods(): List<BudgetPeriod> {
        val periods = mutableListOf<BudgetPeriod>()
        val firstMonth = YearMonth.of(2025, 1)
        for (offset in 0 until PERIOD_MONTHS) {
            val month = firstMonth.plusMonths(offset.toLong())
            periods += BudgetPeriod(month.atDay(1), month.atDay(15), periods.size)
            periods += BudgetPeriod(month.atDay(16), month.atEndOfMonth(), periods.size)
        }
        return periods
    }

    private fun generateTransactions(): List<Transaction> {
        val random = Random(42)
        val categories = listOf("food", "bills", "fun", "savings")
        val start = LocalDate.of(2025, 1, 1)
        val daySpan = 729L
        return List(TRANSACTION_COUNT) { index ->
            val date = start.plusDays((index % (daySpan + 1)).toLong())
            // Fixed-second UTC instants keep ISO strings lexicographically sortable.
            val createdAt = date.atTime(12, 0).toInstant(ZoneOffset.UTC)
                .plusSeconds((index % 3_600).toLong())
            val income = random.nextInt(100) < 15
            if (income) {
                Transaction(
                    id = "tx-${index.toString().padStart(6, '0')}",
                    accountId = "cash",
                    kind = TransactionKind.INCOME,
                    amount = Money.ofCentavos(500_000L + random.nextInt(1_500_000)),
                    date = date,
                    categoryId = null,
                    transferGroupId = null,
                    payee = "Payday",
                    note = null,
                    createdAt = createdAt,
                )
            } else {
                Transaction(
                    id = "tx-${index.toString().padStart(6, '0')}",
                    accountId = "cash",
                    kind = TransactionKind.EXPENSE,
                    amount = Money.ofCentavos(500L + random.nextInt(100_000)),
                    date = date,
                    categoryId = categories[random.nextInt(categories.size)],
                    transferGroupId = null,
                    payee = "Merchant ${random.nextInt(200)}",
                    note = null,
                    createdAt = createdAt,
                )
            }
        }
    }

    private inline fun <T> measure(label: String, block: () -> T): Double {
        val start = System.nanoTime()
        block()
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        println("[perf] %-44s %.1f ms".format(label, elapsedMs))
        return elapsedMs
    }
}
