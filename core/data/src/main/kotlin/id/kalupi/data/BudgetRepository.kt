package id.kalupi.data

import id.kalupi.data.mapper.toCategory
import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toPaySchedule
import id.kalupi.data.mapper.toAllocation
import id.kalupi.database.dao.AccountBalance
import id.kalupi.database.dao.AccountDao
import id.kalupi.database.dao.AllocationDao
import id.kalupi.database.dao.CategoryAmount
import id.kalupi.database.dao.CategoryDao
import id.kalupi.database.dao.CategoryEnvelopeTotal
import id.kalupi.database.dao.InvalidTransactionRow
import id.kalupi.database.dao.PayScheduleDao
import id.kalupi.database.dao.TransactionDao
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.PayScheduleEntity
import id.kalupi.domain.schedule.DefaultPayScheduleCalculator
import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.PaySchedule
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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

private data class HomeTransactionData(
    val activity: List<CategoryEnvelopeTotal>,
    val invalidCreditLine: List<InvalidTransactionRow>,
    val invalidKinds: List<String>,
    val trailingExpense: List<CategoryAmount>,
    val usedAccountIds: List<String>,
)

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
    // Summed in SQL so a 100k ledger never materialises every transaction row.
    fun observeEnvelopes(): Flow<List<EnvelopeRow>> = combine(
        categoryDao.observeAll(),
        allocationDao.observeAll(),
        transactionDao.observeEnvelopeTotals(),
    ) { categoryRows, allocationRows, activityRows ->
        val assignedByCategory = assignedByCategory(allocationRows)
        val activityByCategory = activityByCategory(activityRows)
        categoryRows.map { row ->
            val category = row.toCategory()
            val assigned = assignedByCategory[category.id] ?: Money.ZERO
            val available = assigned + (activityByCategory[category.id] ?: Money.ZERO)
            EnvelopeRow(category, available, assigned)
        }.filterNot { it.category.archived }
    }

    // Archiving with money is blocked (spec 7.5): the balance must move first. One read of the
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

    // Home only needs aggregates: signed balances, envelope totals, trailing spend, and one
    // fail-closed validation probe. No query loads the transaction table into memory.
    fun observeHome(): Flow<HomeSnapshot> {
        val trailingTo = today()
        val trailingFrom = trailingTo.minusDays(TRAILING_HOME_DAYS)
        val transactionFlow = combine(
            transactionDao.observeEnvelopeTotals(),
            transactionDao.observeInvalidCreditLineTransaction(),
            transactionDao.observeExpenseByCategory(trailingFrom.toString(), trailingTo.toString()),
            transactionDao.observeUsedAccountIds(),
            transactionDao.observeInvalidKinds(),
        ) { activity, invalidCreditLine, trailingExpense, usedAccountIds, invalidKinds ->
            HomeTransactionData(activity, invalidCreditLine, invalidKinds, trailingExpense, usedAccountIds)
        }
        return combine(
            accountDao.observeBalances(),
            categoryDao.observeAll(),
            allocationDao.observeAll(),
            transactionFlow,
            payScheduleDao.observeAll(),
        ) { balances, categoryRows, allocationRows, transactionData, scheduleRows ->
            validateTransactions(balances, transactionData)
            snapshot(balances, categoryRows, allocationRows, transactionData, scheduleRows, trailingTo)
        }.flowOn(Dispatchers.Default)
    }

    private fun snapshot(
        balances: List<AccountBalance>,
        categoryRows: List<CategoryEntity>,
        allocationRows: List<AllocationEntity>,
        transactionData: HomeTransactionData,
        scheduleRows: List<PayScheduleEntity>,
        todayDate: LocalDate,
    ): HomeSnapshot {
        val netCashable = Money.ofCentavos(balances.sumOf { it.centavos })
        val assignedByCategory = assignedByCategory(allocationRows)
        val activityByCategory = activityByCategory(transactionData.activity)
        val envelopeRows = categoryRows.map { row ->
            val category = row.toCategory()
            val assigned = assignedByCategory[category.id] ?: Money.ZERO
            val available = assigned + (activityByCategory[category.id] ?: Money.ZERO)
            EnvelopeRow(category, available, assigned)
        }
        val totalAvailable = envelopeRows.fold(Money.ZERO) { total, row -> total + row.available }
        val readyToAssign = netCashable - totalAvailable
        val safeToSpend = envelopeRows
            .filter { it.category.envelopeType == EnvelopeType.SPENDABLE }
            .fold(Money.ZERO) { total, row -> total + row.available }
        // Phase 1 stores one active schedule row; if several exist the latest effectiveFrom wins.
        // shortcut: nextPayday is as of the last DB write, refresh at midnight when the UI exists.
        val schedule = scheduleRows.map { it.toPaySchedule() }.maxByOrNull { it.effectiveFrom }
        val nextPayday = schedule?.let { DefaultPayScheduleCalculator(it).nextPayday(todayDate) }
        // Mirror observeEnvelopes per category, then keep the most negative available row.
        val worstEnvelope = envelopeRows
            .filterNot { it.category.archived }
            .filter { it.available.isNegative() }
            .minByOrNull { it.available }
        val spendableCategoryIds = envelopeRows
            .filter { it.category.envelopeType == EnvelopeType.SPENDABLE }
            .map { it.category.id }
            .toSet()
        val trailing30DaySpend = transactionData.trailingExpense
            .filter { it.categoryId in spendableCategoryIds }
            .fold(Money.ZERO) { total, row -> total + Money.ofCentavos(row.centavos) }
        // Spec 7.10 order: deficit (netCashable < 0) is reported before over-assignment.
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

    private fun activityByCategory(rows: List<CategoryEnvelopeTotal>): Map<String, Money> =
        rows.associate { it.categoryId to Money.ofCentavos(it.centavos) }

    private fun assignedByCategory(rows: List<AllocationEntity>): Map<String, Money> =
        rows.groupBy { it.categoryId }.mapValues { (_, allocations) ->
            allocations.fold(Money.ZERO) { total, row -> total + Money.ofCentavos(row.assignedCentavos) }
        }

    private fun validateTransactions(balances: List<AccountBalance>, data: HomeTransactionData) {
        val knownAccountIds = balances.map { it.accountId }.toSet()
        val unknownAccountId = data.usedAccountIds.firstOrNull { it !in knownAccountIds }
        if (unknownAccountId != null) {
            throw IllegalArgumentException("transaction references unknown account $unknownAccountId")
        }
        data.invalidKinds.firstOrNull()?.let { kind ->
            throw IllegalArgumentException("unknown transaction kind '$kind'")
        }
        val bad = data.invalidCreditLine.firstOrNull() ?: return
        throw IllegalArgumentException("transaction ${bad.id}: ${bad.kind} is not valid on a credit line")
    }

    private companion object {
        const val TRAILING_HOME_DAYS = 30L
    }
}
