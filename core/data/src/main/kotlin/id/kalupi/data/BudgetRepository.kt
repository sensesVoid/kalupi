package id.kalupi.data

import id.kalupi.data.mapper.toAccount
import id.kalupi.data.mapper.toAllocation
import id.kalupi.data.mapper.toCategory
import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toPaySchedule
import id.kalupi.data.mapper.toTransaction
import id.kalupi.database.dao.AccountBalance
import id.kalupi.database.dao.AccountDao
import id.kalupi.database.dao.AllocationDao
import id.kalupi.database.dao.CategoryDao
import id.kalupi.database.dao.PayScheduleDao
import id.kalupi.database.dao.TransactionDao
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.PayScheduleEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.domain.envelope.EnvelopeEngine
import id.kalupi.domain.schedule.DefaultPayScheduleCalculator
import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.PaySchedule
import id.kalupi.model.SignRules
import id.kalupi.model.TransactionKind
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

enum class HomeState {
    NORMAL, DEFICIT, OVER_ASSIGNED
}

data class HomeSnapshot(
    val netCashable: Money,
    val readyToAssign: Money,
    val safeToSpend: Money,
    val nextPayday: LocalDate?,
    val state: HomeState,
    val worstEnvelope: EnvelopeRow? = null,
    val trailing30DaySpend: Money = Money.ZERO,
)

data class EnvelopeRow(val category: Category, val available: Money, val assigned: Money = Money.ZERO)

class BudgetRepository(
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val allocationDao: AllocationDao,
    private val payScheduleDao: PayScheduleDao,
    private val today: () -> LocalDate = { LocalDate.now() },
) {

    suspend fun addCategory(category: Category) {
        categoryDao.insert(category.toEntity())
    }

    fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeAll().map { rows -> rows.filterNot { it.archived }.map { it.toCategory() } }

    fun observeSchedules(): Flow<List<PaySchedule>> =
        payScheduleDao.observeAll().map { rows -> rows.map { it.toPaySchedule() } }

    // One row per category with the cumulative available amount. Every Plan screen reads this.
    fun observeEnvelopes(): Flow<List<EnvelopeRow>> = combine(
        categoryDao.observeAll(),
        allocationDao.observeAll(),
        transactionDao.observeAll(),
    ) { categoryRows, allocationRows, transactionRows ->
        val allocations = allocationRows.map { it.toAllocation() }
        val transactions = transactionRows.map { it.toTransaction() }
        categoryRows.map { row ->
            val category = row.toCategory()
            val assigned = allocations
                .filter { it.categoryId == category.id }
                .fold(Money.ZERO) { total, allocation -> total + allocation.assigned }
            EnvelopeRow(category, EnvelopeEngine.available(category, allocations, transactions), assigned)
        }.filterNot { it.category.archived }
    }

    // Archiving with money is blocked (spec §7.5): the balance must move first. One read of the
    // envelopes flow gives the category and its available amount from the same emission.
    suspend fun archiveCategory(id: String) {
        val row = observeEnvelopes().first().singleOrNull { it.category.id == id } ?: error("unknown category $id")
        require(row.available.isZero()) {
            "a category holding ${MoneyFormatter.format(row.available)} cannot be archived"
        }
        categoryDao.archive(id)
    }

    // @Upsert replaces a row rather than adding to it, so merge here: a second assign to the
    // same (categoryId, periodId) sums into the existing row, matching EnvelopeEngine.assign.
    suspend fun addAllocation(allocation: Allocation, openPeriodId: String) {
        require(allocation.periodId == openPeriodId) {
            "period ${allocation.periodId} is not the open period $openPeriodId"
        }
        val existing = allocationDao.byKey(allocation.categoryId, allocation.periodId)?.toAllocation()
        val merged = if (existing == null) {
            allocation
        } else {
            allocation.copy(assigned = existing.assigned + allocation.assigned)
        }
        allocationDao.upsert(merged.toEntity())
    }

    suspend fun addPaySchedule(schedule: PaySchedule) {
        payScheduleDao.insert(schedule.toEntity())
    }

    fun observeHome(): Flow<HomeSnapshot> = combine(
        combine(accountDao.observeBalances(), accountDao.observeAll()) { balances, accounts ->
            balances to accounts
        },
        transactionDao.observeAll(),
        categoryDao.observeAll(),
        allocationDao.observeAll(),
        payScheduleDao.observeAll(),
    ) { (balances, accounts), transactions, categories, allocations, schedules ->
        snapshot(balances, accounts, transactions, categories, allocations, schedules)
    }.flowOn(Dispatchers.Default) // mapping and engine math leave the collector's thread (Main in UI)

    private fun snapshot(
        balances: List<AccountBalance>,
        accountEntities: List<AccountEntity>,
        transactionEntities: List<TransactionEntity>,
        categoryEntities: List<CategoryEntity>,
        allocationEntities: List<AllocationEntity>,
        scheduleEntities: List<PayScheduleEntity>,
    ): HomeSnapshot {
        val transactions = transactionEntities.map { it.toTransaction() }
        // Fail closed before any figure is computed: the SQL balance would happily count an
        // impossible account/kind pair (e.g. INCOME on a credit line) that Ledger.balance rejects.
        val accountsById = accountEntities.map { it.toAccount() }.associateBy { it.id }
        for (tx in transactions) {
            val account = accountsById[tx.accountId]
                ?: throw IllegalArgumentException(
                    "transaction ${tx.id} references unknown account ${tx.accountId}",
                )
            val result = SignRules.validate(account.type, tx.kind)
            require(result.isSuccess) { "transaction ${tx.id}: ${result.exceptionOrNull()?.message}" }
        }
        val categories = categoryEntities.map { it.toCategory() }
        val allocations = allocationEntities.map { it.toAllocation() }
        val netCashable = Money.ofCentavos(balances.sumOf { it.centavos })
        // Derived, never accumulated. Allocations are read in full (unfiltered) because
        // EnvelopeEngine.available sums all periods; the write path is guarded instead —
        // addAllocation rejects any period other than the open one.
        val readyToAssign = netCashable - EnvelopeEngine.totalAvailable(categories, allocations, transactions)
        val safeToSpend = EnvelopeEngine.safeToSpend(categories, allocations, transactions)
        // Phase 1 stores one active schedule row; if several exist the latest effectiveFrom wins.
        // shortcut: nextPayday is as of the last DB write, refresh at midnight when the UI exists.
        val todayDate = today()
        val schedule = scheduleEntities.map { it.toPaySchedule() }.maxByOrNull { it.effectiveFrom }
        val nextPayday = schedule?.let { DefaultPayScheduleCalculator(it).nextPayday(todayDate) }
        // Mirror observeEnvelopes per category, then keep the most negative available row.
        val worstEnvelope = categories
            .filterNot { it.archived }
            .map { category ->
                val assigned = allocations
                    .filter { it.categoryId == category.id }
                    .fold(Money.ZERO) { total, allocation -> total + allocation.assigned }
                EnvelopeRow(category, EnvelopeEngine.available(category, allocations, transactions), assigned)
            }
            .filter { it.available.isNegative() }
            .minByOrNull { it.available }
        val categoriesById = categories.associateBy { it.id }
        val trailingStart = todayDate.minusDays(30)
        val trailing30DaySpend = transactions
            .filter { tx ->
                tx.kind == TransactionKind.EXPENSE &&
                    categoriesById[tx.categoryId]?.envelopeType == EnvelopeType.SPENDABLE &&
                    !tx.date.isBefore(trailingStart) &&
                    !tx.date.isAfter(todayDate)
            }
            .fold(Money.ZERO) { total, tx -> total + tx.amount }
        // Spec §7.10 order: deficit (netCashable < 0) is reported before over-assignment.
        val state = when {
            netCashable.isNegative() -> HomeState.DEFICIT
            readyToAssign.isNegative() -> HomeState.OVER_ASSIGNED
            else -> HomeState.NORMAL
        }
        return HomeSnapshot(
            netCashable = netCashable,
            readyToAssign = readyToAssign,
            safeToSpend = safeToSpend,
            nextPayday = nextPayday,
            state = state,
            worstEnvelope = worstEnvelope,
            trailing30DaySpend = trailing30DaySpend,
        )
    }
}
