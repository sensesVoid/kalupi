package id.kalupi.domain.debt

import id.kalupi.model.Money
import kotlin.math.abs

// Only what project() can fill (P5); the effective rate is derived separately below.
data class DebtProjection(val monthsToClear: Int, val totalInterest: Money)

object DebtProjector {

    // -1 cannot be a real month count: 0 already means nothing is owed.
    const val UNPAYABLE: Int = -1

    private const val MAX_MONTHS: Int = 600

    // 12 months per year times 10000 bps per 100 percent.
    private const val MONTHLY_BPS_DENOMINATOR: Int = 120_000
    private const val MAX_BPS: Int = 100_000
    private const val SEARCH_ITERATIONS: Int = 40

    fun project(balance: Money, annualRateBps: Int?, payment: Money): DebtProjection {
        require(payment > Money.ZERO) { "payment must be positive" }
        require(!balance.isNegative()) { "balance must not be negative" }
        require(annualRateBps == null || annualRateBps >= 0) { "annual rate must not be negative" }

        if (annualRateBps == null) {
            val months = (balance.centavos + payment.centavos - 1) / payment.centavos
            return DebtProjection(months.toInt(), Money.ZERO)
        }

        var remainingCents = balance.centavos
        var totalInterestCents = 0L
        var months = 0
        while (remainingCents > 0 && months < MAX_MONTHS) {
            val interestCents = monthlyInterestCents(remainingCents, annualRateBps)
            if (payment.centavos <= interestCents) break
            totalInterestCents += interestCents
            months++
            val dueCents = remainingCents + interestCents
            remainingCents = dueCents - minOf(payment.centavos, dueCents)
        }
        return if (remainingCents == 0L) {
            DebtProjection(months, Money.ofCentavos(totalInterestCents))
        } else {
            DebtProjection(UNPAYABLE, Money.ofCentavos(totalInterestCents))
        }
    }

    fun effectiveRateBps(principal: Money, termPeriods: Int, fixedPayment: Money): Int? {
        require(termPeriods > 0) { "termPeriods must be positive" }
        if (fixedPayment.centavos * termPeriods.toLong() <= principal.centavos) return null

        var lo = 0
        var hi = MAX_BPS
        var bestBps = 0
        var bestAbsCents = Long.MAX_VALUE
        repeat(SEARCH_ITERATIONS) {
            val mid = (lo + hi) / 2
            val finalCents = finalBalanceCents(principal.centavos, mid, fixedPayment.centavos, termPeriods)
            val diff = abs(finalCents)
            if (diff < bestAbsCents) {
                bestAbsCents = diff
                bestBps = mid
            }
            if (finalCents > 0) hi = mid else lo = mid
        }
        return bestBps
    }

    // shortcut: truncating interest (<=1c/month under HALF_UP); upgrade only if that centavo matters.
    private fun monthlyInterestCents(balanceCents: Long, bps: Int): Long =
        balanceCents * bps / MONTHLY_BPS_DENOMINATOR

    private fun finalBalanceCents(principalCents: Long, bps: Int, paymentCents: Long, termPeriods: Int): Long {
        var balanceCents = principalCents
        repeat(termPeriods) {
            // Saturate instead of letting balance * bps overflow and wrap the sign.
            if (bps > 0 && balanceCents > 0 && balanceCents > Long.MAX_VALUE / bps) return Long.MAX_VALUE
            balanceCents += monthlyInterestCents(balanceCents, bps) - paymentCents
        }
        return balanceCents
    }
}
