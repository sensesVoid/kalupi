package id.kalupi.domain.insight

import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import java.time.LocalDate

private fun formatMoney(money: Money): String = MoneyFormatter.format(money)

object PaydayCrunchRule : InsightRule {

    private const val RUNWAY_DAYS: Int = 7

    override fun evaluate(snapshot: FinancialSnapshot): Insight? {
        val payday = snapshot.nextPayday
        return if (payday != null) paydayCrunch(snapshot, payday) else runwayWarning(snapshot)
    }

    private fun paydayCrunch(snapshot: FinancialSnapshot, payday: LocalDate): Insight? {
        if (snapshot.spendable >= snapshot.obligationsBeforeNextPayday) return null
        return Insight(
            id = "payday-crunch",
            title = "Payday crunch",
            explanation = "Your spendable total is below the obligations due before your next payday on $payday.",
            figures = listOf(
                "Spendable: ${formatMoney(snapshot.spendable)}",
                "Due before payday: ${formatMoney(snapshot.obligationsBeforeNextPayday)}",
                "Next payday: $payday",
            ),
            confidence = Confidence.HIGH,
        )
    }

    private fun runwayWarning(snapshot: FinancialSnapshot): Insight? {
        val dailyAverage = snapshot.trailingDailyAverage
        // shortcut: a zero trailing average gives no measurable runway, so it never warns.
        val hasBaseline = dailyAverage > Money.ZERO
        // Only obligations actually due inside the 7-day window count: a bill due in three
        // weeks does not make the runway urgent.
        val dueWithinRunway = snapshot.obligationsDueWithinRunway
        val hasObligations = dueWithinRunway > Money.ZERO
        // Runway under RUNWAY_DAYS days, compared by multiplication so money is never divided.
        val underLimit = hasBaseline && snapshot.spendable < dailyAverage * RUNWAY_DAYS
        val fires = hasBaseline && hasObligations && underLimit
        val runwayDays = if (hasBaseline) {
            (snapshot.spendable.centavos / dailyAverage.centavos).coerceAtLeast(0L)
        } else {
            0L
        }
        return if (!fires) {
            null
        } else {
            Insight(
                id = "runway-warning",
                title = "Runway warning",
                explanation = "At your recent daily spending, your spendable total would last fewer than " +
                    "$RUNWAY_DAYS days, and obligations are still outstanding.",
                figures = listOf(
                    "Spendable: ${formatMoney(snapshot.spendable)}",
                    "Trailing daily average: ${formatMoney(snapshot.trailingDailyAverage)}",
                    "Estimated runway: $runwayDays days",
                    "Obligations due within 7 days: ${formatMoney(dueWithinRunway)}",
                ),
                confidence = Confidence.HIGH,
            )
        }
    }
}

object CategoryDriftRule : InsightRule {

    // 120% as 6/5, so the 20% test stays in Long centavos with no floating point.
    private const val DRIFT_NUMERATOR: Int = 6
    private const val DRIFT_DENOMINATOR: Int = 5
    private const val PERCENT: Int = 100

    // The drift threshold as a whole percentage, for the figures line.
    private const val DRIFT_PERCENT: Int = DRIFT_NUMERATOR * PERCENT / DRIFT_DENOMINATOR - PERCENT

    // ₱200.00 in centavos.
    private const val MIN_INCREASE_CENTAVOS: Long = 20_000
    private const val FULL_HISTORY_MONTHS: Int = 3

    override fun evaluate(snapshot: FinancialSnapshot): Insight? =
        snapshot.envelopes.firstNotNullOfOrNull { driftFor(it) }

    private fun driftFor(history: EnvelopeHistory): Insight? {
        // monthlyActivity is prior calendar months oldest first, current calendar month last.
        val priorMonths = history.monthlyActivity.dropLast(1)
        val current = history.monthlyActivity.lastOrNull()
        return when {
            history.type != EnvelopeType.SPENDABLE -> null
            current == null -> null
            priorMonths.isEmpty() -> null
            else -> driftInsight(history, current, priorMonths)
        }
    }

    private fun driftInsight(
        history: EnvelopeHistory,
        current: Money,
        priorMonths: List<Money>,
    ): Insight? {
        val average = priorMonths.fold(Money.ZERO) { acc, month -> acc + month } / priorMonths.size
        // Fires only when current exceeds the prior-months average by both more than 20%
        // (current * 5 > average * 6; any positive current when the average is zero) and
        // more than ₱200.00. Confidence is HIGH only with three prior months of history.
        val overTwentyPercent = if (average <= Money.ZERO) {
            current > Money.ZERO
        } else {
            current * DRIFT_DENOMINATOR > average * DRIFT_NUMERATOR
        }
        val increase = current - average
        val fires = overTwentyPercent && increase.centavos > MIN_INCREASE_CENTAVOS
        // Confidence is HIGH only with >= 3 prior months of non-zero activity; default LOW.
        val priorMonthsNonZero = history.monthlyActivity.dropLast(1).count { it.centavos != 0L }
        val confidence = if (priorMonthsNonZero >= FULL_HISTORY_MONTHS) Confidence.HIGH else Confidence.LOW
        return if (!fires) {
            null
        } else {
            Insight(
                id = "category-drift:${history.envelopeId}",
                title = "${history.name} spending is up",
                explanation = "${history.name} spending this month is well above its prior-month average. " +
                    "Check whether this is a one-off or needs a bigger assignment.",
                figures = listOf(
                    "${history.name} this month: ${formatMoney(current)}",
                    "Prior ${priorMonths.size}-month average: ${formatMoney(average)}",
                    "Increase: ${formatMoney(increase)}",
                    "Threshold: over $DRIFT_PERCENT% above the prior-month average",
                    "Threshold: increase over ${formatMoney(Money.ofCentavos(MIN_INCREASE_CENTAVOS))}",
                ),
                confidence = confidence,
            )
        }
    }
}

object OverspendRule : InsightRule {

    private const val COVER_COUNT: Int = 2

    override fun evaluate(snapshot: FinancialSnapshot): Insight? {
        val overspent = snapshot.envelopeBalance.entries
            .filter { it.value.isNegative() }
            .minByOrNull { it.value } ?: return null
        val overspentName = envelopeName(snapshot, overspent.key)
        val shortfall = -overspent.value
        val covers = snapshot.envelopeBalance.entries
            .filter { it.value > Money.ZERO }
            .sortedByDescending { it.value }
            .take(COVER_COUNT)
        val coverNames = covers.map { envelopeName(snapshot, it.key) }
        val explanation = if (coverNames.isEmpty()) {
            "$overspentName is ${formatMoney(shortfall)} below zero, and no envelope has a positive " +
                "balance to cover it from."
        } else {
            "$overspentName is ${formatMoney(shortfall)} below zero. It could be covered from " +
                "${coverNames.joinToString(" or ")}."
        }
        return Insight(
            id = "overspend:${overspent.key}",
            title = "$overspentName is overspent",
            explanation = explanation,
            figures = listOf("Shortfall: ${formatMoney(shortfall)}") +
                covers.map { "Could cover from ${envelopeName(snapshot, it.key)}: ${formatMoney(it.value)}" },
            confidence = Confidence.HIGH,
        )
    }

    private fun envelopeName(snapshot: FinancialSnapshot, envelopeId: String): String =
        snapshot.envelopes.firstOrNull { it.envelopeId == envelopeId }?.name ?: envelopeId
}

// SPEC order: payday crunch/runway, category drift, envelope overspend.
object InsightRules {
    val all: List<InsightRule> = listOf(PaydayCrunchRule, CategoryDriftRule, OverspendRule)
}
