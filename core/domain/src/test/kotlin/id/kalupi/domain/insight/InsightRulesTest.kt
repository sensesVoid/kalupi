package id.kalupi.domain.insight

import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class InsightRulesTest {

    @Test fun `crunch fires with both figures when spendable is below obligations due before payday`() {
        val insight = PaydayCrunchRule.evaluate(
            snapshot(spendable = Money.ofPesos(1_000), obligations = Money.ofPesos(2_400)),
        )

        assertNotNull(insight)
        val fired = insight!!
        assertEquals("payday-crunch", fired.id)
        assertEquals(
            listOf(
                "Spendable: ₱1,000.00",
                "Due before payday: ₱2,400.00",
                "Next payday: 2026-12-30",
            ),
            fired.figures,
        )
        assertEquals(Confidence.HIGH, fired.confidence)
        assertTrue(fired.explanation.contains("below"))
    }

    @Test fun `crunch does not fire when spendable covers obligations due before payday`() {
        assertNull(
            PaydayCrunchRule.evaluate(
                snapshot(spendable = Money.ofPesos(3_000), obligations = Money.ofPesos(2_400)),
            ),
        )
        // Exactly covering them is not below them.
        assertNull(
            PaydayCrunchRule.evaluate(
                snapshot(spendable = Money.ofPesos(2_400), obligations = Money.ofPesos(2_400)),
            ),
        )
    }

    @Test fun `runway fires in irregular mode under seven days with obligations outstanding`() {
        val insight = PaydayCrunchRule.evaluate(
            snapshot(
                spendable = Money.ofPesos(500),
                obligations = Money.ofPesos(800),
                nextPayday = null,
                trailingDailyAverage = Money.ofPesos(100),
            ),
        )

        assertNotNull(insight)
        val fired = insight!!
        assertEquals("runway-warning", fired.id)
        assertEquals(
            listOf(
                "Spendable: ₱500.00",
                "Trailing daily average: ₱100.00",
                "Estimated runway: 5 days",
                "Obligations due within 7 days: ₱800.00",
            ),
            fired.figures,
        )
    }

    @Test fun `runway does not fire when the runway is seven days or more`() {
        // Exactly 7 days at ₱100 a day.
        assertNull(
            PaydayCrunchRule.evaluate(
                snapshot(
                    spendable = Money.ofPesos(700),
                    obligations = Money.ofPesos(800),
                    nextPayday = null,
                    trailingDailyAverage = Money.ofPesos(100),
                ),
            ),
        )
        assertNull(
            PaydayCrunchRule.evaluate(
                snapshot(
                    spendable = Money.ofPesos(1_000),
                    obligations = Money.ofPesos(800),
                    nextPayday = null,
                    trailingDailyAverage = Money.ofPesos(100),
                ),
            ),
        )
        // No measurable runway when nothing was spent recently.
        assertNull(
            PaydayCrunchRule.evaluate(
                snapshot(
                    spendable = Money.ofPesos(100),
                    obligations = Money.ofPesos(800),
                    nextPayday = null,
                    trailingDailyAverage = Money.ZERO,
                ),
            ),
        )
    }

    @Test fun `runway does not fire without obligations outstanding`() {
        assertNull(
            PaydayCrunchRule.evaluate(
                snapshot(
                    spendable = Money.ofPesos(500),
                    obligations = Money.ZERO,
                    nextPayday = null,
                    trailingDailyAverage = Money.ofPesos(100),
                ),
            ),
        )
    }

    @Test fun `drift fires past both the twenty percent and two hundred peso thresholds`() {
        val insight = CategoryDriftRule.evaluate(
            snapshot(envelopes = listOf(history(activityPesos = listOf(1_000, 1_000, 1_000, 1_500)))),
        )

        assertNotNull(insight)
        val fired = insight!!
        assertEquals("category-drift:food", fired.id)
        assertEquals("Food spending is up", fired.title)
        assertEquals(
            listOf(
                "Food this month: ₱1,500.00",
                "Prior 3-month average: ₱1,000.00",
                "Increase: ₱500.00",
                "Threshold: over 20% above the prior-month average",
                "Threshold: increase over ₱200.00",
            ),
            fired.figures,
        )
        assertTrue(fired.explanation.contains("Food"))
    }

    @Test fun `drift does not fire just under twenty percent even when the increase is over two hundred pesos`() {
        // ₱380 over a ₱2,000 average is 19%: over ₱200, not over 20%.
        assertNull(
            CategoryDriftRule.evaluate(
                snapshot(envelopes = listOf(history(activityPesos = listOf(2_000, 2_000, 2_000, 2_380)))),
            ),
        )
        // Exactly 20% over is not more than 20%.
        assertNull(
            CategoryDriftRule.evaluate(
                snapshot(envelopes = listOf(history(activityPesos = listOf(2_000, 2_000, 2_000, 2_400)))),
            ),
        )
    }

    @Test fun `drift does not fire just under two hundred pesos even when the increase is over twenty percent`() {
        // ₱199 over a ₱500 average is nearly 40%: over 20%, not over ₱200.
        assertNull(
            CategoryDriftRule.evaluate(
                snapshot(envelopes = listOf(history(activityPesos = listOf(500, 500, 500, 699)))),
            ),
        )
        // Exactly ₱200 over is not more than ₱200.
        assertNull(
            CategoryDriftRule.evaluate(
                snapshot(envelopes = listOf(history(activityPesos = listOf(500, 500, 500, 700)))),
            ),
        )
    }

    @Test fun `drift does not fire without prior months or for a non-spendable envelope`() {
        assertNull(
            CategoryDriftRule.evaluate(
                snapshot(envelopes = listOf(history(activityPesos = listOf(1_500)))),
            ),
        )
        assertNull(
            CategoryDriftRule.evaluate(
                snapshot(
                    envelopes = listOf(
                        history(type = EnvelopeType.RESERVED, activityPesos = listOf(1_000, 1_000, 1_000, 1_500)),
                    ),
                ),
            ),
        )
    }

    @Test fun `drift confidence is LOW with one prior month and HIGH with three prior months`() {
        val low = CategoryDriftRule.evaluate(
            snapshot(envelopes = listOf(history(activityPesos = listOf(1_000, 1_500)))),
        )
        assertNotNull(low)
        assertEquals(Confidence.LOW, low!!.confidence)
        assertEquals("Prior 1-month average: ₱1,000.00", low.figures[1])

        val high = CategoryDriftRule.evaluate(
            snapshot(envelopes = listOf(history(activityPesos = listOf(1_000, 1_000, 1_000, 1_500)))),
        )
        assertNotNull(high)
        assertEquals(Confidence.HIGH, high!!.confidence)
    }

    @Test fun `a day-one envelope drifts at LOW confidence`() {
        // Only current-month activity exists; the builder pads the prior months with zeros,
        // which must not count as three observed months of history.
        val snapshot = FinancialSnapshotBuilder.build(
            transactions = listOf(
                TransactionLine(
                    Money.ofPesos(1_500),
                    id.kalupi.model.TransactionKind.EXPENSE,
                    LocalDate.of(2026, 12, 20),
                    "food",
                ),
            ),
            envelopeBalances = mapOf("food" to Money.ofPesos(500)),
            envelopeNames = mapOf("food" to "Food"),
            obligations = emptyList(),
            today = LocalDate.of(2026, 12, 20),
            nextPayday = null,
            envelopeTypes = mapOf("food" to EnvelopeType.SPENDABLE),
        )

        val insight = CategoryDriftRule.evaluate(snapshot)

        assertNotNull(insight)
        assertEquals(Confidence.LOW, insight!!.confidence)
    }

    @Test fun `runway does not fire when the obligation is due after the runway window`() {
        val today = LocalDate.of(2026, 12, 20)
        val snapshot = FinancialSnapshotBuilder.build(
            transactions = listOf(
                TransactionLine(
                    Money.ofPesos(3_000),
                    id.kalupi.model.TransactionKind.EXPENSE,
                    today,
                    "food",
                ),
            ),
            envelopeBalances = mapOf("food" to Money.ofPesos(500)),
            envelopeNames = mapOf("food" to "Food"),
            obligations = listOf(today.plusDays(20) to Money.ofPesos(800)),
            today = today,
            nextPayday = null,
            envelopeTypes = mapOf("food" to EnvelopeType.SPENDABLE),
        )

        assertNull(PaydayCrunchRule.evaluate(snapshot))
    }

    @Test fun `runway fires when the obligation is due inside the runway window`() {
        val today = LocalDate.of(2026, 12, 20)
        val snapshot = FinancialSnapshotBuilder.build(
            transactions = listOf(
                TransactionLine(
                    Money.ofPesos(3_000),
                    id.kalupi.model.TransactionKind.EXPENSE,
                    today,
                    "food",
                ),
            ),
            envelopeBalances = mapOf("food" to Money.ofPesos(500)),
            envelopeNames = mapOf("food" to "Food"),
            obligations = listOf(today.plusDays(3) to Money.ofPesos(800)),
            today = today,
            nextPayday = null,
            envelopeTypes = mapOf("food" to EnvelopeType.SPENDABLE),
        )

        val insight = PaydayCrunchRule.evaluate(snapshot)
        assertNotNull(insight)
        assertEquals("runway-warning", insight!!.id)
        assertTrue(insight.figures.contains("Obligations due within 7 days: ₱800.00"))
    }

    @Test fun `overspend names the two largest positive envelopes that could cover the shortfall`() {
        val insight = OverspendRule.evaluate(
            snapshot(
                envelopes = listOf(
                    history(id = "food", name = "Food", activityPesos = listOf(300)),
                    history(id = "utilities", name = "Utilities", activityPesos = listOf(100)),
                    history(id = "transport", name = "Transport", activityPesos = listOf(100)),
                    history(id = "fun", name = "Fun", activityPesos = listOf(50)),
                ),
                envelopeBalance = mapOf(
                    "food" to Money.ofPesos(-300),
                    "utilities" to Money.ofPesos(1_000),
                    "transport" to Money.ofPesos(800),
                    "fun" to Money.ofPesos(50),
                ),
            ),
        )

        assertNotNull(insight)
        val fired = insight!!
        assertEquals("overspend:food", fired.id)
        assertEquals("Food is overspent", fired.title)
        assertEquals(
            listOf(
                "Shortfall: ₱300.00",
                "Could cover from Utilities: ₱1,000.00",
                "Could cover from Transport: ₱800.00",
            ),
            fired.figures,
        )
        assertTrue(fired.explanation.contains("Utilities"))
        assertTrue(fired.explanation.contains("Transport"))
    }

    @Test fun `overspend still fires when no envelope can cover it`() {
        val insight = OverspendRule.evaluate(
            snapshot(envelopeBalance = mapOf("food" to Money.ofPesos(-300))),
        )

        assertNotNull(insight)
        val fired = insight!!
        // No history for food, so the id stands in for the name.
        assertEquals("food is overspent", fired.title)
        assertEquals(listOf("Shortfall: ₱300.00"), fired.figures)
        assertTrue(fired.explanation.contains("no envelope"))
    }

    @Test fun `healthy snapshot fires nothing`() {
        val healthy = snapshot(
            spendable = Money.ofPesos(10_000),
            obligations = Money.ofPesos(1_000),
            envelopes = listOf(history(activityPesos = listOf(1_000, 1_000, 1_000, 1_100))),
            envelopeBalance = mapOf("food" to Money.ofPesos(5_000), "rent" to Money.ofPesos(5_000)),
        )

        assertTrue(InsightRules.all.mapNotNull { it.evaluate(healthy) }.isEmpty())
    }

    @Test fun `rules are exposed in SPEC order`() {
        val firing = snapshot(
            spendable = Money.ofPesos(1_000),
            obligations = Money.ofPesos(2_400),
            envelopes = listOf(history(activityPesos = listOf(1_000, 1_000, 1_000, 1_500))),
            envelopeBalance = mapOf("food" to Money.ofPesos(-300), "rent" to Money.ofPesos(5_000)),
        )

        assertEquals(
            listOf("payday-crunch", "category-drift:food", "overspend:food"),
            InsightRules.all.mapNotNull { it.evaluate(firing) }.map { it.id },
        )
    }

    @Suppress("LongParameterList")
    private fun snapshot(
        spendable: Money = Money.ofPesos(10_000),
        obligations: Money = Money.ZERO,
        nextPayday: LocalDate? = LocalDate.of(2026, 12, 30),
        trailingDailyAverage: Money = Money.ofPesos(100),
        envelopes: List<EnvelopeHistory> = emptyList(),
        envelopeBalance: Map<String, Money> = emptyMap(),
    ): FinancialSnapshot = FinancialSnapshot(
        spendable = spendable,
        income = Money.ofPesos(20_000),
        expense = Money.ofPesos(3_000),
        envelopes = envelopes,
        obligationsBeforeNextPayday = obligations,
        nextPayday = nextPayday,
        trailingDailyAverage = trailingDailyAverage,
        envelopeBalance = envelopeBalance,
        obligationsDueWithinRunway = obligations,
    )

    private fun history(
        id: String = "food",
        name: String = "Food",
        type: EnvelopeType = EnvelopeType.SPENDABLE,
        activityPesos: List<Long>,
    ): EnvelopeHistory = EnvelopeHistory(
        envelopeId = id,
        name = name,
        type = type,
        monthlyActivity = activityPesos.map { Money.ofPesos(it) },
    )
}
