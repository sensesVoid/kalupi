package id.kalupi.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SignRulesTest {
    @Test fun `expense decreases any account including a credit line`() {
        assertEquals(-1, SignRules.direction(TransactionKind.EXPENSE))
        assertEquals(
            Money.ofCentavos(-1000),
            SignRules.delta(AccountType.CREDIT_LINE, TransactionKind.EXPENSE, Money.ofCentavos(1000))
        )
    }
    @Test fun `transfer legs oppose each other regardless of account type`() {
        assertEquals(
            Money.ofCentavos(-500),
            SignRules.delta(AccountType.BANK, TransactionKind.TRANSFER_OUT, Money.ofCentavos(500))
        )
        assertEquals(
            Money.ofCentavos(500),
            SignRules.delta(AccountType.CREDIT_LINE, TransactionKind.TRANSFER_IN, Money.ofCentavos(500))
        )
    }
    @Test fun `income on a credit line is rejected`() {
        assertTrue(SignRules.validate(AccountType.CREDIT_LINE, TransactionKind.INCOME).isFailure)
    }
    @Test fun `loan proceeds on a credit line is rejected`() {
        assertTrue(SignRules.validate(AccountType.CREDIT_LINE, TransactionKind.LOAN_PROCEEDS).isFailure)
        assertTrue(SignRules.validate(AccountType.BANK, TransactionKind.LOAN_PROCEEDS).isSuccess)
    }
    @Test fun `debt payment on a credit line is rejected in favour of a transfer`() {
        assertTrue(SignRules.validate(AccountType.CREDIT_LINE, TransactionKind.DEBT_PAYMENT).isFailure)
    }
    @Test fun `card expense is valid`() {
        assertTrue(SignRules.validate(AccountType.CREDIT_LINE, TransactionKind.EXPENSE).isSuccess)
    }
    @Test fun `every kind has exactly one direction`() {
        TransactionKind.entries.forEach {
            assertTrue(SignRules.direction(it) in listOf(-1, 1))
        }
    }
}
