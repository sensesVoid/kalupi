package id.kalupi.domain.debt

import id.kalupi.model.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DebtProjectorTest {

    @Test fun `a zero rate loan clears in principal over payment months`() {
        val p = DebtProjector.project(Money.ofPesos(10_000), annualRateBps = 0, payment = Money.ofPesos(1_000))
        assertEquals(10, p.monthsToClear)
        assertEquals(Money.ZERO, p.totalInterest)
    }

    @Test fun `a missing rate means no interest and months round up`() {
        val p = DebtProjector.project(Money.ofPesos(10_000), annualRateBps = null, payment = Money.ofPesos(3_000))
        assertEquals(4, p.monthsToClear)
        assertEquals(Money.ZERO, p.totalInterest)
    }

    @Test fun `interest compounds monthly and is reported`() {
        // Hand amortization in pesos, payment 1000, monthly interest = balance * 1200 / 120000, truncated to centavos:
        // M1 interest 100.00 -> balance 9100.00; M2 91.00 -> 8191.00; M3 81.91 -> 7272.91; M4 72.72 -> 6345.63;
        // then interest 63.45, 54.09, 44.63, 35.07, 25.42, 15.68 leaves 583.97 after M10.
        // M11 interest 5.83, final payment 589.80 (<= the 1000 payment). Interest sum = 589.80.
        val p = DebtProjector.project(Money.ofPesos(10_000), annualRateBps = 1200, payment = Money.ofPesos(1_000))
        assertEquals(11, p.monthsToClear)
        assertEquals(Money.ofCentavos(58_980), p.totalInterest)
    }

    @Test fun `a payment below the interest is unpayable`() {
        // First month interest is 100.00, above the 50 payment, so no interest has accrued yet.
        val p = DebtProjector.project(Money.ofPesos(10_000), 1200, Money.ofPesos(50))
        assertEquals(DebtProjector.UNPAYABLE, p.monthsToClear)
        assertEquals(Money.ZERO, p.totalInterest)
    }

    @Test fun `a payment that barely covers interest does not clear within the cap`() {
        // Payment 100.01 against 100.00 first-month interest repays 1 centavo of principal first;
        // after 600 months 9407.00 is still owed, so the cap reports unpayable, not a false 600.
        val p = DebtProjector.project(Money.ofPesos(10_000), 1200, Money.ofCentavos(10_001))
        assertEquals(DebtProjector.UNPAYABLE, p.monthsToClear)
        assertTrue(p.totalInterest > Money.ZERO)
    }

    @Test fun `a zero balance is already clear`() {
        val p = DebtProjector.project(Money.ZERO, 1200, Money.ofPesos(1_000))
        assertEquals(0, p.monthsToClear)
        assertEquals(Money.ZERO, p.totalInterest)
    }

    @Test fun `a marketed zero percent rate is replaced by the derived one`() {
        val derived = DebtProjector.effectiveRateBps(
            Money.ofPesos(10_000), termPeriods = 12, fixedPayment = Money.ofPesos(900),
        )
        assertNotNull(derived)
        assertTrue(requireNotNull(derived) > 0)
    }

    @Test fun `insufficient inputs give no effective rate`() {
        assertNull(
            DebtProjector.effectiveRateBps(
                Money.ofPesos(10_000), termPeriods = 12, fixedPayment = Money.ofPesos(10),
            ),
        )
    }

    @Test fun `projecting at the derived rate clears in exactly the term`() {
        // At 1445 bps, 12 payments of 900 leave -0.20; at 1446 they leave +0.42, so 1445 is closest to zero.
        // Projecting makes 12 payments (11 x 900 plus a final 899.80) with 799.80 total interest.
        val principal = Money.ofPesos(10_000)
        val payment = Money.ofPesos(900)
        val rate = requireNotNull(DebtProjector.effectiveRateBps(principal, termPeriods = 12, fixedPayment = payment))
        val p = DebtProjector.project(principal, rate, payment)
        assertEquals(12, p.monthsToClear)
        assertEquals(Money.ofCentavos(79_980), p.totalInterest)
    }

    @Test fun `invalid inputs are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            DebtProjector.project(Money.ofPesos(10_000), 1200, Money.ZERO)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DebtProjector.project(Money.ofPesos(-1), 1200, Money.ofPesos(1_000))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DebtProjector.project(Money.ofPesos(10_000), -1, Money.ofPesos(1_000))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DebtProjector.effectiveRateBps(Money.ofPesos(10_000), termPeriods = 0, fixedPayment = Money.ofPesos(900))
        }
    }
}
