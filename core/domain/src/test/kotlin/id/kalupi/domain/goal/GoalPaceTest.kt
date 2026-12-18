package id.kalupi.domain.goal

import id.kalupi.model.Money
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

class GoalPaceTest {

    @Test fun `on_track_goal_target_1000_available_400_30days_period_15`() {
        val today = LocalDate.of(2026, 12, 18)
        val targetDate = today.plusDays(30)
        val result = GoalPace.of(
            target = Money.ofPesos(1000),
            available = Money.ofPesos(400),
            targetDate = targetDate,
            today = today,
            periodLengthDays = 15
        )
        assertEquals(Money.ofPesos(300), result.requiredPerPeriod)
        assertNotNull(result.completion)
        assertTrue(result.onTrack)
        assertEquals(targetDate, result.completion)
    }

    @Test fun `behind_goal_available_0_target_1000_14days_period_15`() {
        val today = LocalDate.of(2026, 12, 18)
        val targetDate = today.plusDays(14)
        val result = GoalPace.of(
            target = Money.ofPesos(1000),
            available = Money.ZERO,
            targetDate = targetDate,
            today = today,
            periodLengthDays = 15
        )
        assertEquals(Money.ofPesos(1000), result.requiredPerPeriod)
        assertNotNull(result.completion)
        assertFalse(result.onTrack)
    }

    @Test fun `already_complete_goal_available_ge_target`() {
        val today = LocalDate.of(2026, 12, 18)
        val result = GoalPace.of(
            target = Money.ofPesos(500),
            available = Money.ofPesos(1000),
            targetDate = today.plusDays(30),
            today = today,
            periodLengthDays = 15
        )
        assertEquals(Money.ZERO, result.requiredPerPeriod)
        assertEquals(today, result.completion)
        assertTrue(result.onTrack)
    }

    @Test fun `irregular_mode_small_contribution_rate`() {
        val today = LocalDate.of(2026, 12, 18)
        val targetDate = today.plusDays(30)
        val requiredResult = GoalPace.of(
            target = Money.ofPesos(1000),
            available = Money.ofPesos(400),
            targetDate = targetDate,
            today = today,
            periodLengthDays = 15,
            contributionRate = null
        )
        val irregularResult = GoalPace.of(
            target = Money.ofPesos(1000),
            available = Money.ofPesos(400),
            targetDate = targetDate,
            today = today,
            periodLengthDays = 15,
            contributionRate = Money.ofPesos(50)
        )
        assertEquals(requiredResult.requiredPerPeriod, irregularResult.requiredPerPeriod)
        assertNotNull(irregularResult.completion)
        assertTrue(irregularResult.completion!!.isAfter(requiredResult.completion!!))
    }

    @Test fun `zero_contribution_rate_gives_null_completion`() {
        val today = LocalDate.of(2026, 12, 18)
        val targetDate = today.plusDays(30)
        val result = GoalPace.of(
            target = Money.ofPesos(1000),
            available = Money.ofPesos(400),
            targetDate = targetDate,
            today = today,
            periodLengthDays = 15,
            contributionRate = Money.ZERO
        )
        assertNull(result.completion)
        assertFalse(result.onTrack)
    }

    @Test fun `invalid_periodLengthDays_0_throws`() {
        val today = LocalDate.of(2026, 12, 18)
        val targetDate = today.plusDays(30)
        assertThrows(IllegalArgumentException::class.java) {
            GoalPace.of(
                target = Money.ofPesos(1000),
                available = Money.ofPesos(400),
                targetDate = targetDate,
                today = today,
                periodLengthDays = 0
            )
        }
    }

    @Test fun `negative_target_throws`() {
        val today = LocalDate.of(2026, 12, 18)
        val targetDate = today.plusDays(30)
        assertThrows(IllegalArgumentException::class.java) {
            GoalPace.of(
                target = Money.ofPesos(-100),
                available = Money.ZERO,
                targetDate = targetDate,
                today = today,
                periodLengthDays = 15
            )
        }
    }
}
