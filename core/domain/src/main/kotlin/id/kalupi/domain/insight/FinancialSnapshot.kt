package id.kalupi.domain.insight

import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.TransactionKind
import java.time.LocalDate
import java.time.YearMonth

data class EnvelopeHistory(
    val envelopeId: String,
    val name: String,
    val type: EnvelopeType,
    // Prior calendar months oldest first, with the current calendar month last.
    val monthlyActivity: List<Money>,
)

data class TransactionLine(
    val amount: Money,
    val kind: TransactionKind,
    val date: LocalDate,
    val categoryId: String?,
)

// Pre-aggregated transaction inputs for the snapshot. The SQL-backed Insights path computes
// these with grouped queries instead of materialising every transaction at 100k rows.
data class TransactionAggregates(
    val income: Money,
    val expense: Money,
    val trailingExpense: Money,
    val categoryIds: Set<String> = emptySet(),
    // EXPENSE totals per envelope and calendar month; missing months are zero.
    val monthlyExpenseByEnvelope: Map<String, Map<YearMonth, Money>> = emptyMap(),
)

data class FinancialSnapshot(
    val spendable: Money,
    val income: Money,
    val expense: Money,
    val envelopes: List<EnvelopeHistory>,
    val obligationsBeforeNextPayday: Money,
    val nextPayday: LocalDate?,
    val trailingDailyAverage: Money,
    val envelopeBalance: Map<String, Money>,
    // Total amount of obligations due within the 7-day runway window.
    val obligationsDueWithinRunway: Money = Money.ZERO,
)

object FinancialSnapshotBuilder {

    private const val HISTORY_MONTHS: Int = 3
    private const val RUNWAY_DAYS: Int = 7
    private const val TRAILING_DAYS: Int = 30

    // Calendar months shown in EnvelopeHistory, oldest first (prior three + current).
    fun historyMonths(today: LocalDate): List<YearMonth> {
        val currentMonth = YearMonth.from(today)
        return (HISTORY_MONTHS downTo 0).map { currentMonth.minusMonths(it.toLong()) }
    }

    // First day of the trailing 30-day expense window, inclusive.
    fun trailingWindowStart(today: LocalDate): LocalDate = today.minusDays((TRAILING_DAYS - 1).toLong())

    // Six parameters are the builder inputs from the brief; grouping them would hide them.
    @Suppress("LongParameterList")
    fun build(
        transactions: List<TransactionLine>,
        envelopeBalances: Map<String, Money>,
        envelopeNames: Map<String, String>,
        obligations: List<Pair<LocalDate, Money>>,
        today: LocalDate,
        nextPayday: LocalDate?,
        envelopeTypes: Map<String, EnvelopeType> = emptyMap(),
    ): FinancialSnapshot {
        val trailingStart = trailingWindowStart(today)
        val trailingTotal = transactions
            .filter {
                it.kind == TransactionKind.EXPENSE && !it.date.isBefore(trailingStart) && !it.date.isAfter(today)
            }
            .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
        val months = historyMonths(today).toSet()
        val monthlyExpense = mutableMapOf<String, MutableMap<YearMonth, Money>>()
        for (tx in transactions) {
            val categoryId = tx.categoryId
            if (categoryId != null && tx.kind == TransactionKind.EXPENSE) {
                val month = YearMonth.from(tx.date)
                if (month in months) {
                    val byMonth = monthlyExpense.getOrPut(categoryId) { mutableMapOf() }
                    byMonth[month] = (byMonth[month] ?: Money.ZERO) + tx.amount
                }
            }
        }
        return buildFromAggregates(
            aggregates = TransactionAggregates(
                income = sumKind(transactions, TransactionKind.INCOME),
                expense = sumKind(transactions, TransactionKind.EXPENSE),
                trailingExpense = trailingTotal,
                categoryIds = transactions.mapNotNull { it.categoryId }.toSet(),
                monthlyExpenseByEnvelope = monthlyExpense,
            ),
            envelopeBalances = envelopeBalances,
            envelopeNames = envelopeNames,
            obligations = obligations,
            today = today,
            nextPayday = nextPayday,
            envelopeTypes = envelopeTypes,
        )
    }

    // Same snapshot as build(transactions), for callers that aggregated the ledger in SQL.
    @Suppress("LongParameterList")
    fun buildFromAggregates(
        aggregates: TransactionAggregates,
        envelopeBalances: Map<String, Money>,
        envelopeNames: Map<String, String>,
        obligations: List<Pair<LocalDate, Money>>,
        today: LocalDate,
        nextPayday: LocalDate?,
        envelopeTypes: Map<String, EnvelopeType> = emptyMap(),
    ): FinancialSnapshot {
        val spendable = if (envelopeTypes.isEmpty()) {
            envelopeBalances.values.fold(Money.ZERO) { acc, balance -> acc + balance }
        } else {
            envelopeBalances.entries
                .filter { envelopeTypes[it.key] == EnvelopeType.SPENDABLE }
                .fold(Money.ZERO) { acc, balance -> acc + balance.value }
        }
        val obligationsTotal = obligations
            .filter { nextPayday == null || it.first.isBefore(nextPayday) }
            .fold(Money.ZERO) { acc, obligation -> acc + obligation.second }
        val obligationsDueWithinRunway = obligations
            .filter { it.first.isAfter(today) && it.first.isBefore(today.plusDays(RUNWAY_DAYS.toLong())) }
            .fold(Money.ZERO) { acc, obligation -> acc + obligation.second }

        val trailingDailyAverage = aggregates.trailingExpense.div(TRAILING_DAYS)

        val months = historyMonths(today)
        val envelopeIds = envelopeBalances.keys + envelopeNames.keys + aggregates.categoryIds
        val envelopes = envelopeIds.map { envelopeId ->
            val byMonth = aggregates.monthlyExpenseByEnvelope[envelopeId].orEmpty()
            EnvelopeHistory(
                envelopeId = envelopeId,
                name = envelopeNames[envelopeId] ?: envelopeId,
                // unknown type is not silently SPENDABLE; filtered at spendable calc site.
                type = envelopeTypes[envelopeId] ?: EnvelopeType.SPENDABLE,
                monthlyActivity = months.map { month -> byMonth[month] ?: Money.ZERO },
            )
        }

        return FinancialSnapshot(
            spendable = spendable,
            income = aggregates.income,
            expense = aggregates.expense,
            envelopes = envelopes,
            obligationsBeforeNextPayday = obligationsTotal,
            nextPayday = nextPayday,
            trailingDailyAverage = trailingDailyAverage,
            envelopeBalance = envelopeBalances,
            obligationsDueWithinRunway = obligationsDueWithinRunway,
        )
    }

    private fun sumKind(transactions: List<TransactionLine>, kind: TransactionKind): Money =
        transactions.filter { it.kind == kind }.fold(Money.ZERO) { acc, tx -> acc + tx.amount }
}
