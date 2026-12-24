package id.kalupi.insights

import id.kalupi.data.BudgetRepository
import id.kalupi.data.DebtRepository
import id.kalupi.data.EnvelopeRow
import id.kalupi.data.MonthlyTransactionTotal
import id.kalupi.data.PeriodRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.data.TransactionTotals
import id.kalupi.domain.insight.FinancialSnapshotBuilder
import id.kalupi.domain.insight.Insight
import id.kalupi.domain.insight.InsightRules
import id.kalupi.domain.insight.TransactionAggregates
import id.kalupi.domain.schedule.DefaultPayScheduleCalculator
import id.kalupi.model.BudgetPeriod
import id.kalupi.model.Debt
import id.kalupi.model.DebtPayment
import id.kalupi.model.Money
import id.kalupi.model.PaySchedule
import id.kalupi.model.TransactionKind
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class MonthPoint(
    val label: String,
    val income: Money,
    val expense: Money,
    val debt: Money,
)

data class InsightsUiState(
    val spendable: Money = Money.ZERO,
    val income: Money = Money.ZERO,
    val expense: Money = Money.ZERO,
    val insights: List<Insight> = emptyList(),
    val incomeVsExpense: List<MonthPoint> = emptyList(),
    val debtOverTime: List<MonthPoint> = emptyList(),
    val empty: Boolean = true,
)

private data class TransactionSlice(
    val totals: TransactionTotals,
    val monthly: List<MonthlyTransactionTotal>,
    val categoryIds: Set<String>,
)

/**
 * Assembles the immutable [FinancialSnapshot] from repository data (P4-6), evaluates
 * [InsightRules.all] in SPEC order, and derives the monthly chart points. Ledger figures come
 * from grouped SQL aggregates so the 100k scale bar holds without paging every transaction.
 */
class InsightsViewModel(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val periodRepository: PeriodRepository,
    private val debtRepository: DebtRepository,
    private val clock: () -> LocalDate,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(InsightsUiState())
    val state: StateFlow<InsightsUiState> = _state.asStateFlow()

    init {
        scope.launch {
            val today = clock()
            val months = FinancialSnapshotBuilder.historyMonths(today)
            val monthlyFrom = months.first().atDay(1)
            val monthlyUntil = months.last().plusMonths(1).atDay(1)
            val transactionFlow = combine(
                transactionRepository.observeInsightTotals(
                    trailingFrom = FinancialSnapshotBuilder.trailingWindowStart(today),
                    trailingTo = today,
                ),
                transactionRepository.observeMonthlyTotals(monthlyFrom, monthlyUntil),
                transactionRepository.observeUsedCategoryIds(),
            ) { totals, monthly, categoryIds ->
                TransactionSlice(totals, monthly, categoryIds)
            }
            combine(
                budgetRepository.observeEnvelopes(),
                debtRepository.observeDebts(),
                budgetRepository.observeSchedules(),
                periodRepository.observeOpenPeriod(),
                transactionFlow,
            ) { rows, debts, schedules, openPeriod, slice ->
                Loaded(rows, debts, schedules, openPeriod, slice)
            }.collect { loaded ->
                val payments = debtRepository.payments()
                _state.value = buildState(loaded, payments)
            }
        }
    }

    private data class Loaded(
        val rows: List<EnvelopeRow>,
        val debts: List<Debt>,
        val schedules: List<PaySchedule>,
        val openPeriod: BudgetPeriod?,
        val slice: TransactionSlice,
    )

    private fun buildState(
        loaded: Loaded,
        payments: List<DebtPayment>,
    ): InsightsUiState {
        val today = clock()
        val slice = loaded.slice
        val empty = loaded.rows.isEmpty() && slice.totals.count == 0 && loaded.debts.isEmpty()
        val schedule = loaded.schedules.maxByOrNull { it.effectiveFrom }
        val nextPayday = schedule?.let { DefaultPayScheduleCalculator(it).nextPayday(today) }
        val monthlyExpenseByEnvelope = slice.monthly
            .mapNotNull { row ->
                val categoryId = row.categoryId ?: return@mapNotNull null
                if (row.kind != TransactionKind.EXPENSE) return@mapNotNull null
                categoryId to row
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, rows) ->
                rows.fold(mutableMapOf<YearMonth, Money>()) { acc, row ->
                    acc[row.month] = (acc[row.month] ?: Money.ZERO) + row.amount
                    acc
                }
            }
        // All balances are passed: the builder filters SPENDABLE for the spendable total and
        // keeps every envelope so an overspent reserved/goal envelope can still surface.
        val snapshot = FinancialSnapshotBuilder.buildFromAggregates(
            aggregates = TransactionAggregates(
                income = slice.totals.income,
                expense = slice.totals.expense,
                trailingExpense = slice.totals.trailingExpense,
                categoryIds = slice.categoryIds,
                monthlyExpenseByEnvelope = monthlyExpenseByEnvelope,
            ),
            envelopeBalances = loaded.rows.associate { it.category.id to it.available },
            envelopeNames = loaded.rows.associate { it.category.id to it.category.name },
            obligations = obligations(loaded.debts, today),
            today = today,
            nextPayday = nextPayday,
            envelopeTypes = loaded.rows.associate { it.category.id to it.category.envelopeType },
        )
        val points = if (empty) emptyList() else monthPoints(slice.monthly, loaded.debts, payments, today)
        return InsightsUiState(
            spendable = snapshot.spendable,
            income = snapshot.income,
            expense = snapshot.expense,
            insights = InsightRules.all.mapNotNull { it.evaluate(snapshot) },
            incomeVsExpense = points,
            debtOverTime = points,
            empty = empty,
        )
    }

    private fun monthPoints(
        monthly: List<MonthlyTransactionTotal>,
        debts: List<Debt>,
        payments: List<DebtPayment>,
        today: LocalDate,
    ): List<MonthPoint> {
        val incomeByMonth = monthly
            .filter { it.kind == TransactionKind.INCOME }
            .groupBy { it.month }
            .mapValues { (_, rows) -> rows.fold(Money.ZERO) { acc, row -> acc + row.amount } }
        val expenseByMonth = monthly
            .filter { it.kind == TransactionKind.EXPENSE }
            .groupBy { it.month }
            .mapValues { (_, rows) -> rows.fold(Money.ZERO) { acc, row -> acc + row.amount } }
        return FinancialSnapshotBuilder.historyMonths(today).map { month ->
            MonthPoint(
                label = month.toString(),
                income = incomeByMonth[month] ?: Money.ZERO,
                expense = expenseByMonth[month] ?: Money.ZERO,
                debt = debtAt(month.atEndOfMonth(), debts, payments),
            )
        }
    }

    // Term-loan debt at a month end: opening balance less principal repaid by then.
    // shortcut: credit-line balances are excluded - they derive from linked accounts, which
    // this screen does not load; add AccountRepository when card debt belongs in the chart.
    private fun debtAt(monthEnd: LocalDate, debts: List<Debt>, payments: List<DebtPayment>): Money =
        debts.filterNot { it.isCreditLine }.fold(Money.ZERO) { total, debt ->
            val opening = debt.openingBalance ?: Money.ZERO
            val repaid = payments
                .filter { it.debtId == debt.id && !it.date.isAfter(monthEnd) }
                .fold(Money.ZERO) { acc, payment -> acc + payment.principal }
            val remaining = opening - repaid
            total + if (remaining.isNegative()) Money.ZERO else remaining
        }

    // One upcoming occurrence per debt: the fixed payment, or a credit line's minimum.
    // shortcut: a missed due date rolls to next month's occurrence instead of staying overdue.
    private fun obligations(debts: List<Debt>, today: LocalDate): List<Pair<LocalDate, Money>> =
        debts.mapNotNull { debt ->
            val amount = if (debt.isCreditLine) debt.minimumPayment else debt.fixedPayment
            val day = debt.dueDay
            if (amount == null || day == null) {
                null
            } else {
                val due = nextDueDate(today, day)
                due to amount
            }
        }

    private fun nextDueDate(today: LocalDate, dueDay: Int): LocalDate {
        val thisMonth = today.withDayOfMonth(minOf(dueDay, today.lengthOfMonth()))
        return if (thisMonth.isBefore(today)) {
            val next = today.plusMonths(1)
            next.withDayOfMonth(minOf(dueDay, next.lengthOfMonth()))
        } else {
            thisMonth
        }
    }
}
