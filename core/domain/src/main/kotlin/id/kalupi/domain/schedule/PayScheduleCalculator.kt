package id.kalupi.domain.schedule

import id.kalupi.model.BudgetPeriod
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.min

interface PayScheduleCalculator {
    fun periodContaining(date: LocalDate): BudgetPeriod
    fun periodsBetween(from: LocalDate, to: LocalDate): List<BudgetPeriod>
    fun nextPayday(after: LocalDate): LocalDate?
}

// Seam only: Phase 1 ships no holiday table, so the default provider is empty.
fun interface HolidayProvider {
    fun holidays(): Set<LocalDate>
}

class DefaultPayScheduleCalculator(
    private val schedule: PaySchedule,
    private val bankingDayShift: Boolean = true,
    holidayProvider: HolidayProvider = HolidayProvider { emptySet() },
) : PayScheduleCalculator {

    private val holidays: Set<LocalDate> = holidayProvider.holidays()

    init {
        when (schedule.frequency) {
            PayFrequency.SEMI_MONTHLY -> {
                val day2 = requireNotNull(schedule.anchorDay2) { "semi-monthly schedule requires anchorDay2" }
                require(schedule.anchorDay1 in 1..MAX_ANCHOR_DAY) { "anchor day must be between 1 and 31" }
                require(day2 in 1..MAX_ANCHOR_DAY) { "anchor day must be between 1 and 31" }
            }
            PayFrequency.MONTHLY -> require(schedule.anchorDay1 in 1..MAX_ANCHOR_DAY) {
                "anchor day must be between 1 and 31"
            }
            // Weekly/biweekly anchor on effectiveFrom; irregular has no anchor at all.
            PayFrequency.WEEKLY, PayFrequency.BIWEEKLY, PayFrequency.IRREGULAR -> Unit
        }
    }

    override fun periodContaining(date: LocalDate): BudgetPeriod {
        requireKnownPeriods()
        val starts = startsAround(date)
        val startIndex = starts.indexOfLast { !it.isAfter(date) }
        val start = starts[startIndex]
        return BudgetPeriod(start, starts[startIndex + 1].minusDays(1), periodIndex(start))
    }

    override fun periodsBetween(from: LocalDate, to: LocalDate): List<BudgetPeriod> {
        requireKnownPeriods()
        if (from.isAfter(to)) {
            return emptyList()
        }
        val starts = startsIn(from.minusMonths(PADDING_MONTHS), to.plusMonths(PADDING_MONTHS))
        val firstIndex = starts.indexOfLast { !it.isAfter(from) }
        // Consecutive periods differ by exactly one payday, so count the first index once
        // instead of walking back to the anchor for every period returned.
        val indexOfFirst = periodIndex(starts[firstIndex])
        return starts.drop(firstIndex)
            .takeWhile { !it.isAfter(to) }
            .mapIndexed { offset, start ->
                val next = starts[firstIndex + offset + 1]
                BudgetPeriod(start, next.minusDays(1), indexOfFirst + offset)
            }
    }

    override fun nextPayday(after: LocalDate): LocalDate? {
        // Irregular income has no known next payday, and none may be invented.
        if (schedule.frequency == PayFrequency.IRREGULAR) {
            return null
        }
        return startsAround(after).first { it.isAfter(after) }
    }

    private fun requireKnownPeriods() {
        check(schedule.frequency != PayFrequency.IRREGULAR) {
            "irregular schedule has no known periods: a period opens when income arrives"
        }
    }

    private fun startsAround(date: LocalDate): List<LocalDate> =
        startsIn(date.minusMonths(PADDING_MONTHS), date.plusMonths(PADDING_MONTHS))

    // Over-generates around the window so a payday shifted back across a month edge is still found.
    private fun startsIn(from: LocalDate, to: LocalDate): List<LocalDate> {
        val nominal = when (schedule.frequency) {
            PayFrequency.SEMI_MONTHLY, PayFrequency.MONTHLY -> monthAnchors(from, to)
            PayFrequency.WEEKLY -> steppedPaydays(WEEKLY_STEP_DAYS, from, to)
            PayFrequency.BIWEEKLY -> steppedPaydays(BIWEEKLY_STEP_DAYS, from, to)
            PayFrequency.IRREGULAR -> emptyList()
        }
        return nominal
            .map(::shiftToBankingDay)
            .filter { !it.isBefore(from) && !it.isAfter(to) }
            .distinct()
            .sorted()
    }

    private fun monthAnchors(from: LocalDate, to: LocalDate): List<LocalDate> {
        // Clamp first, then let startsIn apply the banking-day shift to the clamped date.
        val anchors = when (schedule.frequency) {
            PayFrequency.SEMI_MONTHLY -> listOf(
                schedule.anchorDay1,
                checkNotNull(schedule.anchorDay2) { "semi-monthly schedule requires anchorDay2" },
            ).sorted().distinct()
            else -> listOf(schedule.anchorDay1)
        }
        val result = mutableListOf<LocalDate>()
        var month = YearMonth.from(from).minusMonths(2)
        val lastMonth = YearMonth.from(to).plusMonths(2)
        while (!month.isAfter(lastMonth)) {
            anchors.forEach { day -> result.add(month.atDay(min(day, month.lengthOfMonth()))) }
            month = month.plusMonths(1)
        }
        return result
    }

    private fun steppedPaydays(stepDays: Long, from: LocalDate, to: LocalDate): List<LocalDate> {
        // effectiveFrom is the anchor payday: it is the schedule's only date field.
        val anchor = schedule.effectiveFrom
        val marginStart = from.minusDays(GENERATION_MARGIN_DAYS)
        val marginEnd = to.plusDays(GENERATION_MARGIN_DAYS)
        val daysToMarginStart = ChronoUnit.DAYS.between(anchor, marginStart)
        var steps = -Math.floorDiv(-daysToMarginStart, stepDays)
        val result = mutableListOf<LocalDate>()
        while (true) {
            val payday = anchor.plusDays(steps * stepDays)
            if (payday.isAfter(marginEnd)) {
                break
            }
            result.add(payday)
            steps++
        }
        return result
    }

    private fun shiftToBankingDay(date: LocalDate): LocalDate {
        if (!bankingDayShift) {
            return date
        }
        var shifted = date
        while (
            shifted.dayOfWeek == DayOfWeek.SATURDAY ||
            shifted.dayOfWeek == DayOfWeek.SUNDAY ||
            shifted in holidays
        ) {
            shifted = shifted.minusDays(1)
        }
        return shifted
    }

    // Index 0 is the period containing effectiveFrom, so a period's index is the same however it is queried.
    private fun periodIndex(start: LocalDate): Int {
        val anchorStart = startsAround(schedule.effectiveFrom).last { !it.isAfter(schedule.effectiveFrom) }
        if (start == anchorStart) {
            return 0
        }
        return if (start.isAfter(anchorStart)) {
            startsIn(anchorStart.plusDays(1), start).size
        } else {
            -startsIn(start.plusDays(1), anchorStart).size
        }
    }

    private companion object {
        const val MAX_ANCHOR_DAY: Int = 31
        const val PADDING_MONTHS: Long = 3
        const val GENERATION_MARGIN_DAYS: Long = 31
        const val WEEKLY_STEP_DAYS: Long = 7
        const val BIWEEKLY_STEP_DAYS: Long = 14
    }
}
