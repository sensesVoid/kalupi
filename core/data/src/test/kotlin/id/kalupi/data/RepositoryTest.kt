package id.kalupi.data

import androidx.room.Room
import id.kalupi.data.mapper.toAccount
import id.kalupi.data.mapper.toAllocation
import id.kalupi.data.mapper.toBudgetPeriod
import id.kalupi.data.mapper.toCategory
import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toPaySchedule
import id.kalupi.data.mapper.toTransaction
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.BudgetPeriodEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.PayScheduleEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.domain.envelope.EnvelopeEngine
import id.kalupi.domain.insight.FinancialSnapshotBuilder
import id.kalupi.domain.insight.TransactionAggregates
import id.kalupi.domain.insight.TransactionLine
import id.kalupi.domain.invariant.Invariant
import id.kalupi.domain.invariant.InvariantResult
import id.kalupi.domain.ledger.Ledger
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
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// R3 (as in DaoTest): the runner is Robolectric's JUnit 4 runner bridged onto the JUnit
// Platform; assertions are Jupiter per controller rule 10. runBlocking rather than runTest
// because Room dispatches queries to its own executor.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoryTest {

    private lateinit var db: KalupiDatabase
    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var budgetRepository: BudgetRepository
    private var foodInserted = false

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        accountRepository = AccountRepository(db.accountDao())
        transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
        budgetRepository = BudgetRepository(
            accountDao = db.accountDao(),
            transactionDao = db.transactionDao(),
            categoryDao = db.categoryDao(),
            allocationDao = db.allocationDao(),
            payScheduleDao = db.payScheduleDao(),
            today = { TODAY },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `empty database yields a normal home state with zero figures`() = runBlocking {
        val home = budgetRepository.observeHome().first()
        assertEquals(HomeState.NORMAL, home.state)
        assertEquals(Money.ZERO, home.netCashable)
        assertEquals(Money.ZERO, home.readyToAssign)
        assertEquals(Money.ZERO, home.safeToSpend)
        assertNull(home.worstEnvelope)
        assertEquals(Money.ZERO, home.trailing30DaySpend)
    }

    @Test
    fun `home state is deficit when net cashable is negative`() = runBlocking {
        givenCash(5_000)
        givenCardDebt(20_000)
        val home = budgetRepository.observeHome().first()
        assertEquals(HomeState.DEFICIT, home.state)
        assertEquals(Money.ofPesos(-15_000), home.netCashable)
    }

    @Test
    fun `home state is over assigned when cashable is positive but the remainder is negative`() = runBlocking {
        givenCash(5_000)
        assign("food", 9_000)
        val home = budgetRepository.observeHome().first()
        assertEquals(HomeState.OVER_ASSIGNED, home.state)
        assertEquals(Money.ofPesos(-4_000), home.readyToAssign)
    }

    @Test
    fun `home state is normal when all three figures agree`() = runBlocking {
        givenCash(5_000)
        givenSemiMonthlySchedule()
        assign("food", 2_000)
        val home = budgetRepository.observeHome().first()
        assertEquals(HomeState.NORMAL, home.state)
        assertEquals(Money.ofPesos(5_000), home.netCashable)
        assertEquals(Money.ofPesos(3_000), home.readyToAssign)
        assertEquals(Money.ofPesos(2_000), home.safeToSpend)
        assertEquals(LocalDate.of(2026, 12, 30), home.nextPayday)
    }

    @Test
    fun `home snapshot reports the worst envelope and trailing spendable spend`() = runBlocking {
        givenCash(5_000)
        budgetRepository.addCategory(category("food", EnvelopeType.SPENDABLE))
        transactionRepository.add(
            tx("recent", "cash", TransactionKind.EXPENSE, 412, categoryId = "food", date = TODAY.minusDays(10)),
        )
        transactionRepository.add(
            tx("old", "cash", TransactionKind.EXPENSE, 100, categoryId = "food", date = TODAY.minusDays(40)),
        )
        val home = budgetRepository.observeHome().first()
        // Only the 10-day-old spendable expense is inside the trailing 30-day window.
        assertEquals(Money.ofPesos(412), home.trailing30DaySpend)
        assertEquals("food", home.worstEnvelope?.category?.name)
        assertEquals(Money.ofPesos(-512), home.worstEnvelope?.available)
    }

    @Test
    fun `deficit wins when net cashable and the remainder are both negative`() = runBlocking {
        givenCash(5_000)
        givenCardDebt(20_000)
        assign("food", 9_000)
        val home = budgetRepository.observeHome().first()
        assertEquals(Money.ofPesos(-24_000), home.readyToAssign)
        assertEquals(HomeState.DEFICIT, home.state)
    }

    @Test
    fun `irregular schedule has no next payday but the figures still derive`() = runBlocking {
        givenCash(5_000)
        budgetRepository.addPaySchedule(
            PaySchedule(
                id = "schedule-irregular",
                frequency = PayFrequency.IRREGULAR,
                anchorDay1 = 1,
                anchorDay2 = null,
                effectiveFrom = TODAY,
            ),
        )
        assign("food", 2_000)
        val home = budgetRepository.observeHome().first()
        assertNull(home.nextPayday)
        assertEquals(HomeState.NORMAL, home.state)
        assertEquals(Money.ofPesos(2_000), home.safeToSpend)
        assertEquals(Money.ofPesos(3_000), home.readyToAssign)
    }

    @Test
    fun `two assigns to the same category and period merge into one summed row`() = runBlocking {
        assign("food", 2_000)
        assign("food", 1_000)
        val rows = db.allocationDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals(Money.ofPesos(3_000), rows.single().toAllocation().assigned)
    }

    @Test
    fun `assign to a future period is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                budgetRepository.addAllocation(
                    Allocation("food", "2027-01-01", Money.ofPesos(100)),
                    OPEN_PERIOD,
                )
            }
        }
    }

    @Test
    fun `home flow fails closed on income recorded on a credit line`() {
        val thrown = assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                givenCardDebt(1_000)
                db.transactionDao().insert(
                    TransactionEntity(
                        id = "bad-income",
                        accountId = "card",
                        kind = "INCOME",
                        amountCentavos = 100_000,
                        date = "2026-12-10",
                        categoryId = null,
                        transferGroupId = null,
                        payee = "Payee",
                        note = null,
                        createdAt = "2026-12-16T00:00:00Z",
                    ),
                )
                budgetRepository.observeHome().first()
            }
        }
        assertTrue(thrown.message.orEmpty().contains("bad-income"), "message was: ${thrown.message}")
    }

    @Test
    fun `home flow fails closed on an unknown transaction kind`() {
        val thrown = assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                givenCash(1_000)
                db.transactionDao().insert(
                    TransactionEntity(
                        id = "bad-kind",
                        accountId = "cash",
                        kind = "BOGUS",
                        amountCentavos = 100,
                        date = "2026-12-10",
                        categoryId = null,
                        transferGroupId = null,
                        payee = "Payee",
                        note = null,
                        createdAt = "2026-12-16T00:00:00Z",
                    ),
                )
                budgetRepository.observeHome().first()
            }
        }
        assertTrue(
            thrown.message.orEmpty().contains("unknown transaction kind"),
            "message was: ${thrown.message}",
        )
    }

    // Task 9 compensating test (no foreign keys): insert the same model objects through the
    // real mappers into the real database, then require the DAO/repository answers to equal
    // the domain engine's answers for those models. An orphaned or mis-mapped row diverges.
    @Test
    fun `repository answers match the domain engine for the same model objects`() = runBlocking {
        givenSemiMonthlySchedule()
        val accounts = listOf(
            Account("cash", "Cash", AccountType.BANK, Money.ofPesos(10_000), null, false),
            Account("wallet", "Wallet", AccountType.EWALLET, Money.ofPesos(1_000), null, false),
            Account("card", "Card", AccountType.CREDIT_LINE, Money.ZERO, "debt-card", false),
        )
        val categories = listOf(
            category("food", EnvelopeType.SPENDABLE),
            category("bills", EnvelopeType.RESERVED),
            category("adjust", EnvelopeType.ADJUSTMENT),
        )
        val allocations = listOf(
            Allocation("food", "2026-12-01", Money.ofPesos(1_000)),
            Allocation("food", OPEN_PERIOD, Money.ofPesos(8_000)),
            Allocation("bills", OPEN_PERIOD, Money.ofPesos(4_000)),
        )
        val transactions = listOf(
            tx("t1", "cash", TransactionKind.INCOME, 50_000),
            tx("t2", "cash", TransactionKind.EXPENSE, 1_200, categoryId = "food"),
            tx("t3", "card", TransactionKind.EXPENSE, 30_000, categoryId = "food"),
            tx("t4", "card", TransactionKind.REFUND, 500, categoryId = "food"),
            tx("t5", "cash", TransactionKind.TRANSFER_OUT, 2_000, transferGroupId = "g1"),
            tx("t6", "wallet", TransactionKind.TRANSFER_IN, 2_000, transferGroupId = "g1"),
            tx("t7", "cash", TransactionKind.TRANSFER_OUT, 5_000, transferGroupId = "g2"),
            tx("t8", "card", TransactionKind.TRANSFER_IN, 5_000, transferGroupId = "g2"),
            tx("t9", "wallet", TransactionKind.ADJUSTMENT_DECREASE, 100, categoryId = "adjust"),
            tx("t10", "cash", TransactionKind.DEBT_PAYMENT, 3_000, categoryId = "bills"),
            tx("t11", "cash", TransactionKind.ADJUSTMENT_INCREASE, 150, categoryId = "adjust"),
            tx("t12", "cash", TransactionKind.LOAN_PROCEEDS, 5_000),
        )
        accounts.forEach { accountRepository.add(it) }
        categories.forEach { budgetRepository.addCategory(it) }
        allocations.forEach { allocation ->
            // The 2026-12-01 row was written when it was the open period; the guarded write
            // path now only admits the open period, so seed the historical row through the DAO.
            if (allocation.periodId == OPEN_PERIOD) {
                budgetRepository.addAllocation(allocation, OPEN_PERIOD)
            } else {
                db.allocationDao().upsert(allocation.toEntity())
            }
        }
        transactions.forEach { transactionRepository.add(it) }

        // The scenario itself must satisfy the invariant, or the comparison means nothing.
        assertTrue(Invariant.check(accounts, categories, allocations, transactions) is InvariantResult.Holds)

        // Read-back equality pins every mapped field, not just the money arithmetic.
        assertEquals(accounts.toSet(), accountRepository.accounts().toSet())
        assertEquals(categories.toSet(), db.categoryDao().observeAll().first().map { it.toCategory() }.toSet())
        assertEquals(setOf(SEMI_SCHEDULE), db.payScheduleDao().observeAll().first().map { it.toPaySchedule() }.toSet())

        val balances = accountRepository.balances()
        accounts.forEach { account ->
            assertEquals(Ledger.balance(account, transactions), balances[account.id])
        }

        val openPeriodId = DefaultPayScheduleCalculator(SEMI_SCHEDULE)
            .periodContaining(TODAY).start.toString()
        val dbAllocations = db.allocationDao().allocationsUpTo(openPeriodId).map { it.toAllocation() }
        categories.forEach { cat ->
            val dbTxs = transactionRepository.transactionsFor(
                cat.id,
                LocalDate.of(2020, 1, 1),
                LocalDate.of(2030, 12, 31),
            )
            assertEquals(transactions.filter { it.categoryId == cat.id }.toSet(), dbTxs.toSet())
            assertEquals(
                EnvelopeEngine.available(cat, allocations, transactions),
                EnvelopeEngine.available(cat, dbAllocations, dbTxs),
            )
        }
        // The SQL aggregate path must match the domain engine for every transaction kind.
        val envelopeRows = budgetRepository.observeEnvelopes().first().associateBy { it.category.id }
        categories.forEach { cat ->
            val row = envelopeRows.getValue(cat.id)
            assertEquals(EnvelopeEngine.available(cat, allocations, transactions), row.available)
            val expectedAssigned = allocations
                .filter { it.categoryId == cat.id }
                .fold(Money.ZERO) { acc, allocation -> acc + allocation.assigned }
            assertEquals(expectedAssigned, row.assigned)
        }

        val home = budgetRepository.observeHome().first()
        assertEquals(Invariant.netCashable(accounts, transactions), home.netCashable)
        assertEquals(
            Invariant.readyToAssign(accounts, categories, allocations, transactions),
            home.readyToAssign,
        )
        assertEquals(
            EnvelopeEngine.safeToSpend(categories, allocations, transactions),
            home.safeToSpend,
        )
        assertEquals(
            DefaultPayScheduleCalculator(SEMI_SCHEDULE).nextPayday(TODAY),
            home.nextPayday,
        )
        assertEquals(HomeState.NORMAL, home.state)
    }

    @Test
    fun `mappers round trip every entity`() {
        val account = Account("card", "Card", AccountType.CREDIT_LINE, Money.ofPesos(-1_000), "d1", true)
        assertEquals(account, account.toEntity().toAccount())

        val transaction = tx(
            "t", "cash", TransactionKind.TRANSFER_OUT, 2_000, transferGroupId = "g", note = "move",
        )
        val txEntity = transaction.toEntity()
        assertEquals(200_000L, txEntity.amountCentavos)
        assertEquals("TRANSFER_OUT", txEntity.kind)
        assertEquals("2026-12-10", txEntity.date)
        assertEquals("2026-12-16T00:00:00Z", txEntity.createdAt)
        assertEquals(transaction, txEntity.toTransaction())

        val goal = Category(
            id = "savings",
            name = "Savings",
            envelopeType = EnvelopeType.GOAL,
            group = "future",
            rolloverEnabled = true,
            archived = false,
            goalTarget = Money.ofPesos(100_000),
            goalDate = LocalDate.of(2027, 6, 1),
        )
        assertEquals(goal, goal.toEntity().toCategory())

        assertEquals(SEMI_SCHEDULE, SEMI_SCHEDULE.toEntity().toPaySchedule())

        val period = BudgetPeriod(
            start = LocalDate.of(2026, 12, 15),
            end = LocalDate.of(2026, 12, 29),
            index = 23,
            closedAt = Instant.parse("2026-12-31T00:00:00Z"),
        )
        val periodEntity = period.toEntity()
        assertEquals("2026-12-15", periodEntity.id)
        assertEquals(period, periodEntity.toBudgetPeriod())

        val sweep = Allocation("food", OPEN_PERIOD, Money.ofPesos(-500))
        assertEquals(sweep, sweep.toEntity().toAllocation())
    }

    @Test
    fun `mappers reject unknown enum names`() {
        assertThrows(IllegalArgumentException::class.java) { accountEntity(type = "VAULT").toAccount() }
        assertThrows(IllegalArgumentException::class.java) { txnEntity(kind = "GIFT").toTransaction() }
        assertThrows(IllegalArgumentException::class.java) { categoryEntity(envelopeType = "POCKET").toCategory() }
        assertThrows(IllegalArgumentException::class.java) { scheduleEntity(frequency = "DAILY").toPaySchedule() }
    }

    @Test
    fun `mappers reject malformed dates and instants`() {
        assertThrows(DateTimeParseException::class.java) { txnEntity(date = "2026-02-30").toTransaction() }
        assertThrows(DateTimeParseException::class.java) { txnEntity(date = "16-12-2026").toTransaction() }
        assertThrows(DateTimeParseException::class.java) { txnEntity(createdAt = "yesterday").toTransaction() }
        assertThrows(DateTimeParseException::class.java) { scheduleEntity(effectiveFrom = "soon").toPaySchedule() }
        assertThrows(DateTimeParseException::class.java) { categoryEntity(goalDate = "2027-15-01").toCategory() }
        assertThrows(DateTimeParseException::class.java) {
            BudgetPeriodEntity("2026-12-15", "2026-12-15", "2026-12-29", 23, "later").toBudgetPeriod()
        }
        assertThrows(IllegalArgumentException::class.java) {
            // Stored id is the ISO start date; a mismatch is a malformed row, not a silent fix-up.
            BudgetPeriodEntity("2026-12-01", "2026-12-15", "2026-12-29", 23, null).toBudgetPeriod()
        }
    }

    @Test
    fun `SQL insight aggregates match the in-memory snapshot over mixed kinds and archived categories`() =
        runBlocking {
            givenCash(10_000)
            budgetRepository.addCategory(category("food", EnvelopeType.SPENDABLE))
            budgetRepository.addCategory(category("bills", EnvelopeType.RESERVED))
            budgetRepository.addCategory(category("old", EnvelopeType.SPENDABLE).copy(archived = true))
            val transactions = listOf(
                tx("t1", "cash", TransactionKind.EXPENSE, 120, "food", date = LocalDate.of(2026, 12, 10)),
                tx("t2", "cash", TransactionKind.EXPENSE, 80, "bills", date = LocalDate.of(2026, 11, 20)),
                tx("t3", "cash", TransactionKind.EXPENSE, 50, "old", date = LocalDate.of(2026, 10, 5)),
                tx("t4", "cash", TransactionKind.EXPENSE, 25, "ghost", date = LocalDate.of(2026, 9, 10)),
                tx("t5", "cash", TransactionKind.EXPENSE, 30, "food", date = LocalDate.of(2026, 8, 15)),
                tx("t6", "cash", TransactionKind.EXPENSE, 40, "food", date = LocalDate.of(2026, 12, 16)),
                tx("t7", "cash", TransactionKind.EXPENSE, 60, "bills", date = LocalDate.of(2026, 11, 17)),
                tx("t8", "cash", TransactionKind.INCOME, 5_000, date = LocalDate.of(2026, 12, 1)),
                tx("t9", "cash", TransactionKind.INCOME, 1_000, date = LocalDate.of(2026, 10, 15)),
                tx("t10", "cash", TransactionKind.REFUND, 15, "food", date = LocalDate.of(2026, 12, 12)),
                tx(
                    "t11",
                    "cash",
                    TransactionKind.TRANSFER_OUT,
                    200,
                    transferGroupId = "g1",
                    date = LocalDate.of(2026, 12, 11),
                ),
                tx(
                    "t12",
                    "cash",
                    TransactionKind.TRANSFER_IN,
                    200,
                    transferGroupId = "g1",
                    date = LocalDate.of(2026, 12, 11),
                ),
                tx("t13", "cash", TransactionKind.DEBT_PAYMENT, 100, "bills", date = LocalDate.of(2026, 12, 9)),
                tx("t14", "cash", TransactionKind.LOAN_PROCEEDS, 3_000, date = LocalDate.of(2026, 11, 1)),
                tx(
                    "t15",
                    "cash",
                    TransactionKind.ADJUSTMENT_INCREASE,
                    10,
                    "food",
                    date = LocalDate.of(2026, 12, 13),
                ),
                tx(
                    "t16",
                    "cash",
                    TransactionKind.ADJUSTMENT_DECREASE,
                    5,
                    "food",
                    date = LocalDate.of(2026, 12, 14),
                ),
            )
            transactions.forEach { db.transactionDao().insert(it.toEntity()) }

            val today = TODAY
            val envelopeBalances = mapOf(
                "food" to Money.ofPesos(500),
                "bills" to Money.ofPesos(300),
            )
            val envelopeNames = mapOf("food" to "Food", "bills" to "Bills")
            val envelopeTypes = mapOf(
                "food" to EnvelopeType.SPENDABLE,
                "bills" to EnvelopeType.RESERVED,
            )
            val obligations = listOf(
                today.plusDays(3) to Money.ofPesos(100),
                today.plusDays(30) to Money.ofPesos(200),
            )
            val nextPayday = today.plusDays(5)
            val expected = FinancialSnapshotBuilder.build(
                transactions = transactions.map {
                    TransactionLine(it.amount, it.kind, it.date, it.categoryId)
                },
                envelopeBalances = envelopeBalances,
                envelopeNames = envelopeNames,
                obligations = obligations,
                today = today,
                nextPayday = nextPayday,
                envelopeTypes = envelopeTypes,
            )

            val months = FinancialSnapshotBuilder.historyMonths(today)
            val totals = transactionRepository.observeInsightTotals(
                trailingFrom = FinancialSnapshotBuilder.trailingWindowStart(today),
                trailingTo = today,
            ).first()
            val monthly = transactionRepository.observeMonthlyTotals(
                months.first().atDay(1),
                months.last().plusMonths(1).atDay(1),
            ).first()
            val categoryIds = transactionRepository.observeUsedCategoryIds().first()
            val monthlyExpenseByEnvelope = monthly
                .filter { it.kind == TransactionKind.EXPENSE }
                .mapNotNull { row -> row.categoryId?.let { it to row } }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, rows) ->
                    rows.fold(mutableMapOf<YearMonth, Money>()) { acc, row ->
                        acc[row.month] = (acc[row.month] ?: Money.ZERO) + row.amount
                        acc
                    }
                }
            val actual = FinancialSnapshotBuilder.buildFromAggregates(
                aggregates = TransactionAggregates(
                    income = totals.income,
                    expense = totals.expense,
                    trailingExpense = totals.trailingExpense,
                    categoryIds = categoryIds,
                    monthlyExpenseByEnvelope = monthlyExpenseByEnvelope,
                ),
                envelopeBalances = envelopeBalances,
                envelopeNames = envelopeNames,
                obligations = obligations,
                today = today,
                nextPayday = nextPayday,
                envelopeTypes = envelopeTypes,
            )

            assertEquals(Money.ofPesos(6_000), actual.income)
            // Envelope order follows the SQL set's iteration order, which carries no meaning.
            assertEquals(
                expected.copy(envelopes = expected.envelopes.sortedBy { it.envelopeId }),
                actual.copy(envelopes = actual.envelopes.sortedBy { it.envelopeId }),
            )
        }

    private suspend fun givenCash(pesos: Long) {
        accountRepository.add(
            Account("cash", "Cash", AccountType.CASH, Money.ofPesos(pesos), null, false),
        )
    }

    private suspend fun givenCardDebt(pesos: Long) {
        accountRepository.add(
            Account("card", "Card", AccountType.CREDIT_LINE, Money.ofPesos(-pesos), "debt-card", false),
        )
    }

    private suspend fun givenSemiMonthlySchedule() {
        budgetRepository.addPaySchedule(SEMI_SCHEDULE)
    }

    private suspend fun assign(categoryId: String, pesos: Long) {
        if (!foodInserted) {
            budgetRepository.addCategory(category("food", EnvelopeType.SPENDABLE))
            foodInserted = true
        }
        budgetRepository.addAllocation(Allocation(categoryId, OPEN_PERIOD, Money.ofPesos(pesos)), OPEN_PERIOD)
    }

    private fun category(id: String, type: EnvelopeType): Category = Category(
        id = id,
        name = id,
        envelopeType = type,
        group = "test",
        rolloverEnabled = false,
        archived = false,
        goalTarget = if (type == EnvelopeType.GOAL) Money.ofPesos(1_000) else null,
        goalDate = if (type == EnvelopeType.GOAL) LocalDate.of(2027, 1, 1) else null,
    )

    private fun tx(
        id: String,
        accountId: String,
        kind: TransactionKind,
        pesos: Long,
        categoryId: String? = null,
        transferGroupId: String? = null,
        note: String? = null,
        date: LocalDate = LocalDate.of(2026, 12, 10),
    ): Transaction = Transaction(
        id = id,
        accountId = accountId,
        kind = kind,
        amount = Money.ofPesos(pesos),
        date = date,
        categoryId = categoryId,
        transferGroupId = transferGroupId,
        payee = "Payee",
        note = note,
        createdAt = Instant.parse("2026-12-16T00:00:00Z"),
    )

    private fun accountEntity(type: String = "CASH"): AccountEntity = AccountEntity(
        id = "cash",
        name = "Cash",
        type = type,
        openingBalanceCentavos = 500_000,
        debtId = null,
        archived = false,
    )

    private fun txnEntity(
        kind: String = "EXPENSE",
        date: String = "2026-12-10",
        createdAt: String = "2026-12-16T00:00:00Z",
    ): TransactionEntity = TransactionEntity(
        id = "t",
        accountId = "cash",
        kind = kind,
        amountCentavos = 10_000,
        date = date,
        categoryId = "food",
        transferGroupId = null,
        payee = "Payee",
        note = null,
        createdAt = createdAt,
    )

    private fun categoryEntity(envelopeType: String = "SPENDABLE", goalDate: String? = null): CategoryEntity =
        CategoryEntity(
            id = "food",
            name = "food",
            envelopeType = envelopeType,
            group = "test",
            rolloverEnabled = false,
            archived = false,
            goalTargetCentavos = null,
            goalDate = goalDate,
        )

    private fun scheduleEntity(frequency: String = "SEMI_MONTHLY", effectiveFrom: String = "2026-01-01"): PayScheduleEntity =
        PayScheduleEntity(
            id = "schedule-1",
            frequency = frequency,
            anchorDay1 = 15,
            anchorDay2 = 30,
            effectiveFrom = effectiveFrom,
        )

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 16)
        const val OPEN_PERIOD = "2026-12-15"
        val SEMI_SCHEDULE = PaySchedule(
            id = "schedule-1",
            frequency = PayFrequency.SEMI_MONTHLY,
            anchorDay1 = 15,
            anchorDay2 = 30,
            effectiveFrom = LocalDate.of(2026, 1, 1),
        )
    }
}
