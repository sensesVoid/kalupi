package id.kalupi.domain.schedule

import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PayScheduleCalculatorTest {

    @Test fun `semi monthly periods start on the fifteenth and thirtieth`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
        val p = calc.periodContaining(LocalDate.of(2026, 12, 20))
        assertEquals(LocalDate.of(2026, 12, 15), p.start)
        assertEquals(LocalDate.of(2026, 12, 29), p.end)
    }

    @Test fun `semi monthly february shifts the fifteenth back and clamps the thirtieth`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
        val p = calc.periodContaining(LocalDate.of(2026, 2, 20))
        assertEquals(LocalDate.of(2026, 2, 13), p.start)
        // 2026-02-30 does not exist: it clamps to the 28th, which is a Saturday, so the 27th.
        assertEquals(LocalDate.of(2026, 2, 26), p.end)
    }

    @Test fun `anchor 30 in february 2026 clamps to february 28 and shifts to february 27`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
        val p = calc.periodContaining(LocalDate.of(2026, 3, 1))
        assertEquals(LocalDate.of(2026, 2, 27), p.start)
        assertEquals(LocalDate.of(2026, 3, 12), p.end)
    }

    @Test fun `a saturday payday shifts to the preceding friday`() {
        // 2026-12-19 is a Saturday, so the 20th-period does not apply; use a monthly schedule anchored on the 19th
        val calc = DefaultPayScheduleCalculator(monthly(19))
        val p = calc.periodContaining(LocalDate.of(2026, 12, 25))
        assertEquals(LocalDate.of(2026, 12, 18), p.start)
    }

    @Test fun `a sunday payday on 2026-02-15 shifts to friday 2026-02-13`() {
        val calc = DefaultPayScheduleCalculator(monthly(15))
        val p = calc.periodContaining(LocalDate.of(2026, 2, 20))
        assertEquals(LocalDate.of(2026, 2, 13), p.start)
        assertEquals(LocalDate.of(2026, 3, 12), p.end)
    }

    @Test fun `periods do not overlap and leave no gap across a year`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
        val periods = calc.periodsBetween(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        assertTrue(periods.isNotEmpty())
        periods.zipWithNext().forEach { (a, b) -> assertEquals(a.end.plusDays(1), b.start) }
    }

    @Test fun `irregular schedule has no next payday`() {
        val calc = DefaultPayScheduleCalculator(irregular())
        assertNull(calc.nextPayday(LocalDate.of(2026, 12, 16)))
    }

    @Test fun `irregular schedule invents no period for any date`() {
        val calc = DefaultPayScheduleCalculator(irregular())
        assertThrows(IllegalStateException::class.java) {
            calc.periodContaining(LocalDate.of(2026, 12, 16))
        }
        assertThrows(IllegalStateException::class.java) {
            calc.periodsBetween(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        }
    }

    @Test fun `leap year february 29 is a valid anchor`() {
        val calc = DefaultPayScheduleCalculator(monthly(29))
        assertEquals(LocalDate.of(2028, 2, 29), calc.periodContaining(LocalDate.of(2028, 3, 1)).start)
    }

    @Test fun `anchor 29 in february 2026 clamps to february 28 and shifts to february 27`() {
        val calc = DefaultPayScheduleCalculator(monthly(29))
        val p = calc.periodContaining(LocalDate.of(2026, 3, 5))
        assertEquals(LocalDate.of(2026, 2, 27), p.start)
        assertEquals(LocalDate.of(2026, 3, 26), p.end)
    }

    @Test fun `anchor 31 in april 2026 clamps to april 30`() {
        val calc = DefaultPayScheduleCalculator(monthly(31))
        val p = calc.periodContaining(LocalDate.of(2026, 5, 1))
        assertEquals(LocalDate.of(2026, 4, 30), p.start)
        assertEquals(LocalDate.of(2026, 5, 28), p.end)
    }

    @Test fun `monthly 31st period containing 2027-01-01 starts 2026-12-31 across the year boundary`() {
        val calc = DefaultPayScheduleCalculator(monthly(31))
        val p = calc.periodContaining(LocalDate.of(2027, 1, 1))
        assertEquals(LocalDate.of(2026, 12, 31), p.start)
        assertEquals(LocalDate.of(2027, 1, 28), p.end)
    }

    @Test fun `a payday on 2026-02-01 shifting to 2026-01-30 starts its period in january`() {
        // 2026-02-01 is a Sunday, so the February payday is credited on Friday 2026-01-30.
        val calc = DefaultPayScheduleCalculator(monthly(1))
        assertEquals(LocalDate.of(2026, 1, 30), calc.periodContaining(LocalDate.of(2026, 1, 31)).start)
        assertEquals(LocalDate.of(2026, 1, 30), calc.periodContaining(LocalDate.of(2026, 2, 2)).start)
        assertEquals(LocalDate.of(2026, 1, 1), calc.periodContaining(LocalDate.of(2026, 1, 29)).start)
    }

    @Test fun `anchors 30 and 31 clamped in february 2026 do not create a zero-length period`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(30, 31))
        val p = calc.periodContaining(LocalDate.of(2026, 3, 1))
        assertEquals(LocalDate.of(2026, 2, 27), p.start)
        assertEquals(LocalDate.of(2026, 3, 29), p.end)
        // Both anchors clamp onto the same day, so the list must not contain a duplicate start.
        val february = calc.periodsBetween(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28))
        assertEquals(listOf(LocalDate.of(2026, 1, 30), LocalDate.of(2026, 2, 27)), february.map { it.start })
    }

    @Test fun `next payday after the shifted friday 2026-12-18 is 2027-01-19`() {
        val calc = DefaultPayScheduleCalculator(monthly(19))
        assertEquals(LocalDate.of(2026, 12, 18), calc.nextPayday(LocalDate.of(2026, 12, 17)))
        assertEquals(LocalDate.of(2027, 1, 19), calc.nextPayday(LocalDate.of(2026, 12, 18)))
        assertEquals(LocalDate.of(2027, 1, 19), calc.nextPayday(LocalDate.of(2026, 12, 19)))
    }

    @Test fun `next payday after 2026-12-15 is 2026-12-30 for semi monthly 15 and 30`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
        assertEquals(LocalDate.of(2026, 12, 15), calc.nextPayday(LocalDate.of(2026, 12, 14)))
        assertEquals(LocalDate.of(2026, 12, 30), calc.nextPayday(LocalDate.of(2026, 12, 15)))
    }

    @Test fun `banking day shift disabled keeps nominal 2026-02-15 and 2026-02-28 paydays`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30), bankingDayShift = false)
        val p = calc.periodContaining(LocalDate.of(2026, 2, 20))
        assertEquals(LocalDate.of(2026, 2, 15), p.start)
        assertEquals(LocalDate.of(2026, 2, 27), p.end)
    }

    @Test fun `holiday on friday 2026-12-18 shifts the monthly 19th payday to thursday 2026-12-17`() {
        val calc = DefaultPayScheduleCalculator(
            monthly(19),
            holidayProvider = HolidayProvider { setOf(LocalDate.of(2026, 12, 18)) },
        )
        assertEquals(LocalDate.of(2026, 12, 17), calc.periodContaining(LocalDate.of(2026, 12, 25)).start)
    }

    @Test fun `weekly periods from friday 2026-12-18 repeat every 7 days`() {
        val calc = DefaultPayScheduleCalculator(weekly(LocalDate.of(2026, 12, 18)))
        val p = calc.periodContaining(LocalDate.of(2026, 12, 24))
        assertEquals(LocalDate.of(2026, 12, 18), p.start)
        assertEquals(LocalDate.of(2026, 12, 24), p.end)
        assertEquals(LocalDate.of(2026, 12, 25), calc.nextPayday(LocalDate.of(2026, 12, 18)))
        assertEquals(LocalDate.of(2026, 12, 11), calc.periodContaining(LocalDate.of(2026, 12, 17)).start)
    }

    @Test fun `biweekly periods from friday 2026-12-18 repeat every 14 days`() {
        val calc = DefaultPayScheduleCalculator(biweekly(LocalDate.of(2026, 12, 18)))
        assertEquals(LocalDate.of(2026, 12, 18), calc.periodContaining(LocalDate.of(2026, 12, 31)).start)
        assertEquals(LocalDate.of(2027, 1, 1), calc.nextPayday(LocalDate.of(2026, 12, 18)))
        assertEquals(LocalDate.of(2027, 1, 1), calc.periodContaining(LocalDate.of(2027, 1, 2)).start)
        assertEquals(LocalDate.of(2026, 12, 4), calc.periodContaining(LocalDate.of(2026, 12, 17)).start)
    }

    @Test fun `weekly saturday anchor 2026-12-19 shifts to friday 2026-12-18`() {
        val calc = DefaultPayScheduleCalculator(weekly(LocalDate.of(2026, 12, 19)))
        assertEquals(LocalDate.of(2026, 12, 18), calc.periodContaining(LocalDate.of(2026, 12, 20)).start)
        assertEquals(LocalDate.of(2026, 12, 25), calc.nextPayday(LocalDate.of(2026, 12, 20)))
    }

    @Test fun `periods between includes the periods containing both endpoints`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
        val periods = calc.periodsBetween(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        assertEquals(LocalDate.of(2025, 12, 30), periods.first().start)
        assertEquals(LocalDate.of(2026, 12, 30), periods.last().start)
        // The last period ends after the range: its end is set by the 2027-01-15 payday.
        assertEquals(LocalDate.of(2027, 1, 14), periods.last().end)
        periods.zipWithNext().forEach { (a, b) -> assertEquals(a.index + 1, b.index) }
    }

    @Test fun `period index counts from the period containing effectiveFrom 2026-01-01`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30, effectiveFrom = LocalDate.of(2026, 1, 1)))
        assertEquals(0, calc.periodContaining(LocalDate.of(2026, 1, 1)).index)
        assertEquals(23, calc.periodContaining(LocalDate.of(2026, 12, 20)).index)
    }

    @Test fun `periods between a reversed range is empty`() {
        val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
        assertTrue(calc.periodsBetween(LocalDate.of(2026, 12, 31), LocalDate.of(2026, 1, 1)).isEmpty())
    }

    private fun semiMonthly(
        day1: Int,
        day2: Int?,
        effectiveFrom: LocalDate = LocalDate.of(2026, 1, 1),
    ): PaySchedule = PaySchedule(
        id = "semi-monthly",
        frequency = PayFrequency.SEMI_MONTHLY,
        anchorDay1 = day1,
        anchorDay2 = day2,
        effectiveFrom = effectiveFrom,
    )

    private fun monthly(day: Int): PaySchedule = PaySchedule(
        id = "monthly",
        frequency = PayFrequency.MONTHLY,
        anchorDay1 = day,
        anchorDay2 = null,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    // Weekly and biweekly anchor on a payday date, held in effectiveFrom; anchorDay1 mirrors its day of month.
    private fun weekly(anchor: LocalDate): PaySchedule = PaySchedule(
        id = "weekly",
        frequency = PayFrequency.WEEKLY,
        anchorDay1 = anchor.dayOfMonth,
        anchorDay2 = null,
        effectiveFrom = anchor,
    )

    private fun biweekly(anchor: LocalDate): PaySchedule = PaySchedule(
        id = "biweekly",
        frequency = PayFrequency.BIWEEKLY,
        anchorDay1 = anchor.dayOfMonth,
        anchorDay2 = null,
        effectiveFrom = anchor,
    )

    private fun irregular(): PaySchedule = PaySchedule(
        id = "irregular",
        frequency = PayFrequency.IRREGULAR,
        anchorDay1 = 1,
        anchorDay2 = null,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )
}
