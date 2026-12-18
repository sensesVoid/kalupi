package id.kalupi.domain.goal

import id.kalupi.model.Money
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class GoalPace(
    val requiredPerPeriod: Money,
    val completion: LocalDate?,
    val onTrack: Boolean
) {
    companion object {
        // Six parameters are the pacing inputs the brief specifies; grouping them would hide them.
        @Suppress("LongParameterList")
        fun of(
            target: Money,
            available: Money,
            targetDate: LocalDate,
            today: LocalDate,
            periodLengthDays: Int,
            contributionRate: Money? = null
        ): GoalPace {
            require(periodLengthDays > 0) { "periodLengthDays must be positive" }
            require(!target.isNegative()) { "target must not be negative" }

            // remaining = target - available; if negative, use Money.ZERO for pacing
            val remainingCentavos = target.centavos - available.centavos
            val remaining = if (remainingCentavos < 0) Money.ZERO else Money.ofCentavos(remainingCentavos)

            // Already complete goal: available >= target
            if (remaining.isZero()) {
                return GoalPace(
                    requiredPerPeriod = Money.ZERO,
                    completion = today,
                    onTrack = true
                )
            }

            // daysLeft = max(0, ChronoUnit.DAYS.between(today, targetDate))
            val daysLeft = maxOf(0L, ChronoUnit.DAYS.between(today, targetDate)).toInt()
            // periodsRemaining = max(1, daysLeft / periodLengthDays)
            // a past or very near target date means one period
            val periodsRemaining = maxOf(1, daysLeft / periodLengthDays)

            // requiredPerPeriod = remaining / periodsRemaining (Money's HALF_UP division)
            val requiredPerPeriod = remaining.div(periodsRemaining)

            // rate = contributionRate ?: requiredPerPeriod
            val rate = contributionRate ?: requiredPerPeriod

            // if rate <= Money.ZERO then completion = null
            val completion: LocalDate?
            if (rate <= Money.ZERO) {
                completion = null
            } else {
                // periodsToFinish = ceil(remaining.centavos / rate.centavos) in Long
                // ((remaining + rate - 1) / rate)
                val periodsToFinish = (remaining.centavos + rate.centavos - 1) / rate.centavos
                completion = today.plusDays(periodsToFinish * periodLengthDays)
            }

            // onTrack = completion != null && !completion.isAfter(targetDate)
            // a goal that cannot complete is reported plainly, never silently extended
            val onTrack = completion != null && !completion.isAfter(targetDate)

            return GoalPace(requiredPerPeriod, completion, onTrack)
        }
    }
}
