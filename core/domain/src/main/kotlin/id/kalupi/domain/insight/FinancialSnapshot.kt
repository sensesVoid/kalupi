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

data class FinancialSnapshot(
    val spendable: Money,
    val income: Money,
    val expense: Money,
    val envelopes: List<EnvelopeHistory>,
    val obligationsBeforeNextPayday: Money,
    val nextPayday: LocalDate?,
    val trailingDailyAverage: Money,
    val envelopeBalance: Map<String, Money>,
)

object FinancialSnapshotBuilder {

    private const val HISTORY_MONTHS: Int = 3
    private const val TRAILING_DAYS: Int = 30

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
        val spendable = envelopeBalances.values.fold(Money.ZERO) { acc, balance -> acc + balance }
        val obligationsTotal = obligations
            .filter { nextPayday == null || it.first.isBefore(nextPayday) }
            .fold(Money.ZERO) { acc, obligation -> acc + obligation.second }

        val windowStart = today.minusDays((TRAILING_DAYS - 1).toLong())
        val trailingTotal = transactions
            .filter {
                it.kind == TransactionKind.EXPENSE && !it.date.isBefore(windowStart) && !it.date.isAfter(today)
            }
            .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
        // Integer division on centavos truncates, per the brief.
        val trailingDailyAverage = Money.ofCentavos(trailingTotal.centavos / TRAILING_DAYS)

        val currentMonth = YearMonth.from(today)
        // The drift rule compares the current month against the prior three.
        val months = (HISTORY_MONTHS downTo 0).map { currentMonth.minusMonths(it.toLong()) }
        val envelopeIds = envelopeBalances.keys + envelopeNames.keys +
            transactions.mapNotNull { it.categoryId }
        val envelopes = envelopeIds.map { envelopeId ->
            EnvelopeHistory(
                envelopeId = envelopeId,
                name = envelopeNames[envelopeId] ?: envelopeId,
                // shortcut: envelopes without a supplied type count as SPENDABLE until envelopeTypes classifies them.
                type = envelopeTypes[envelopeId] ?: EnvelopeType.SPENDABLE,
                monthlyActivity = monthlyActivity(transactions, envelopeId, months),
            )
        }

        return FinancialSnapshot(
            spendable = spendable,
            income = sumKind(transactions, TransactionKind.INCOME),
            expense = sumKind(transactions, TransactionKind.EXPENSE),
            envelopes = envelopes,
            obligationsBeforeNextPayday = obligationsTotal,
            nextPayday = nextPayday,
            trailingDailyAverage = trailingDailyAverage,
            envelopeBalance = envelopeBalances,
        )
    }

    private fun sumKind(transactions: List<TransactionLine>, kind: TransactionKind): Money =
        transactions.filter { it.kind == kind }.fold(Money.ZERO) { acc, tx -> acc + tx.amount }

    // shortcut: monthly activity counts EXPENSE only (refunds/adjustments not netted),
    // upgrade if drift needs net outflow.
    private fun monthlyActivity(
        transactions: List<TransactionLine>,
        envelopeId: String,
        months: List<YearMonth>,
    ): List<Money> = months.map { month ->
        transactions
            .filter {
                it.kind == TransactionKind.EXPENSE && it.categoryId == envelopeId &&
                    YearMonth.from(it.date) == month
            }
            .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
    }
}
