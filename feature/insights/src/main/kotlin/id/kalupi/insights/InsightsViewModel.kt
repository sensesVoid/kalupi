package id.kalupi.insights

import id.kalupi.data.BudgetRepository
import id.kalupi.data.DebtRepository
import id.kalupi.data.EnvelopeRow
import id.kalupi.data.PeriodRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.data.TransactionRepository.TransactionCursor
import id.kalupi.domain.insight.FinancialSnapshot
import id.kalupi.domain.insight.FinancialSnapshotBuilder
import id.kalupi.domain.insight.Insight
import id.kalupi.domain.insight.InsightRules
import id.kalupi.domain.insight.TransactionLine
import id.kalupi.domain.schedule.DefaultPayScheduleCalculator
import id.kalupi.model.BudgetPeriod
import id.kalupi.model.Debt
import id.kalupi.model.DebtPayment
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PaySchedule
import id.kalupi.model.Transaction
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

/**
 * Assembles the immutable [FinancialSnapshot] from repository data (P4-6), evaluates
 * [InsightRules.all] in SPEC order, and derives the monthly chart points.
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
            combine(
                budgetRepository.observeEnvelopes(),
                debtRepository.observeDebts(),
                budgetRepository.observeSchedules(),
                periodRepository.observeOpenPeriod(),
            ) { rows, debts, schedules, openPeriod ->
                Loaded(rows, debts, schedules, openPeriod)
            }.collect { loaded ->
                val transactions = allTransactions()
                val payments = debtRepository.payments()
                _state.value = buildState(loaded, transactions, payments)
            }
        }
    }

    private data class Loaded(
        val rows: List<EnvelopeRow>,
        val debts: List<Debt>,
        val schedules: List<PaySchedule>,
        val openPeriod: BudgetPeriod?,
    )

    private fun buildState(
        loaded: Loaded,
        transactions: List<Transaction>,
        payments: List<DebtPayment>,
    ): InsightsUiState {
        val today = clock()
        val empty = loaded.rows.isEmpty() && transactions.isEmpty() && loaded.debts.isEmpty()
        val schedule = loaded.schedules.maxByOrNull { it.effectiveFrom }
        val nextPayday = schedule?.let { DefaultPayScheduleCalculator(it).nextPayday(today) }
        // Only SPENDABLE balances are passed: the builder sums them into spendable, and the
        // reserved/goal balances would inflate it.
        val spendableRows = loaded.rows.filter { it.category.envelopeType == EnvelopeType.SPENDABLE }
        val snapshot = FinancialSnapshotBuilder.build(
            transactions = transactions.map { TransactionLine(it.amount, it.kind, it.date, it.categoryId) },
            envelopeBalances = spendableRows.associate { it.category.id to it.available },
            envelopeNames = loaded.rows.associate { it.category.id to it.category.name },
            obligations = obligations(loaded.debts, today),
            today = today,
            nextPayday = nextPayday,
            envelopeTypes = loaded.rows.associate { it.category.id to it.category.envelopeType },
        )
        val points = if (empty) emptyList() else monthPoints(transactions, loaded.debts, payments, today)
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

    // Pages through every transaction: the repository exposes pages, not a full list.
    // shortcut: a full reload per flow emission, fine for a dogfood ledger; page only the
    // chart window when opening the screen ever costs noticeable time.
    private suspend fun allTransactions(): List<Transaction> {
        val result = mutableListOf<Transaction>()
        var cursor: TransactionCursor? = null
        while (true) {
            val page = transactionRepository.page(cursor, PAGE_SIZE)
            result += page
            if (page.size < PAGE_SIZE) return result
            cursor = page.last().let { TransactionCursor(it.date, it.createdAt, it.id) }
        }
    }

    private fun monthPoints(
        transactions: List<Transaction>,
        debts: List<Debt>,
        payments: List<DebtPayment>,
        today: LocalDate,
    ): List<MonthPoint> {
        val current = YearMonth.from(today)
        return (HISTORY_MONTHS downTo 0).map { offset ->
            val month = current.minusMonths(offset.toLong())
            MonthPoint(
                label = month.toString(),
                income = sumKind(transactions, month, TransactionKind.INCOME),
                expense = sumKind(transactions, month, TransactionKind.EXPENSE),
                debt = debtAt(month.atEndOfMonth(), debts, payments),
            )
        }
    }

    private fun sumKind(transactions: List<Transaction>, month: YearMonth, kind: TransactionKind): Money =
        transactions
            .filter { it.kind == kind && YearMonth.from(it.date) == month }
            .fold(Money.ZERO) { total, tx -> total + tx.amount }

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

    private companion object {
        const val PAGE_SIZE: Int = 500
        const val HISTORY_MONTHS: Int = 3
    }
}
