package id.kalupi.domain.ledger

import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Money
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class LedgerTest {

    @Test fun `income raises ready to assign and not an envelope`() {
        val tx = aTransaction(kind = TransactionKind.INCOME, amount = Money.ofPesos(5000))
        assertNull(Ledger.envelopeDelta(tx))
        assertEquals(Money.ofPesos(5000), Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(5000), Ledger.balance(anAccount(AccountType.BANK), listOf(tx)))
    }

    @Test fun `cash expense reduces account and envelope`() {
        val tx = aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofPesos(100), categoryId = "food")
        assertEquals(Money.ofPesos(-100), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(-100), Ledger.balance(anAccount(AccountType.BANK), listOf(tx)))
    }

    @Test fun `credit-line expense makes the credit balance more negative and debits the envelope`() {
        val tx = aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofPesos(100), categoryId = "food")
        assertEquals(Money.ofPesos(-100), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(-100), Ledger.balance(anAccount(AccountType.CREDIT_LINE), listOf(tx)))
    }

    @Test fun `refund to a credit line raises its balance and restores the envelope`() {
        val tx = aTransaction(kind = TransactionKind.REFUND, amount = Money.ofPesos(250), categoryId = "food")
        assertEquals(Money.ofPesos(250), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(
            Money.ofPesos(-750),
            Ledger.balance(anAccount(AccountType.CREDIT_LINE, opening = Money.ofPesos(-1000)), listOf(tx))
        )
    }

    @Test fun `refund to cash raises the account and restores the envelope`() {
        val tx = aTransaction(kind = TransactionKind.REFUND, amount = Money.ofPesos(250), categoryId = "food")
        assertEquals(Money.ofPesos(250), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(250), Ledger.balance(anAccount(AccountType.BANK), listOf(tx)))
    }

    @Test fun `transfer between accounts touches neither envelope nor ready to assign`() {
        val out = aTransaction(
            kind = TransactionKind.TRANSFER_OUT, amount = Money.ofPesos(600), transferGroupId = "g"
        )
        val into = aTransaction(
            kind = TransactionKind.TRANSFER_IN, amount = Money.ofPesos(600), transferGroupId = "g",
            accountId = "wallet"
        )
        assertNull(Ledger.envelopeDelta(out))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(out))
        assertEquals(Money.ofPesos(-600), Ledger.balance(anAccount(AccountType.BANK), listOf(out)))
        assertNull(Ledger.envelopeDelta(into))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(into))
        assertEquals(
            Money.ofPesos(600),
            Ledger.balance(anAccount(AccountType.EWALLET, id = "wallet"), listOf(into))
        )
    }

    @Test fun `repayment of a credit line is a transfer and touches no envelope`() {
        val out = aTransaction(
            kind = TransactionKind.TRANSFER_OUT, amount = Money.ofPesos(600), transferGroupId = "g"
        )
        val intoCredit = aTransaction(
            kind = TransactionKind.TRANSFER_IN, amount = Money.ofPesos(600), transferGroupId = "g",
            accountId = "card"
        )
        assertNull(Ledger.envelopeDelta(out))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(out))
        assertEquals(Money.ofPesos(-600), Ledger.balance(anAccount(AccountType.BANK), listOf(out)))
        assertNull(Ledger.envelopeDelta(intoCredit))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(intoCredit))
        assertEquals(
            Money.ofPesos(-4400),
            Ledger.balance(
                anAccount(AccountType.CREDIT_LINE, opening = Money.ofPesos(-5000), id = "card"),
                listOf(intoCredit)
            )
        )
    }

    @Test fun `loan payment debits the debt-service envelope and the asset account`() {
        val tx = aTransaction(
            kind = TransactionKind.DEBT_PAYMENT, amount = Money.ofPesos(2000), categoryId = "debt-service"
        )
        assertEquals(Money.ofPesos(-2000), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(-2000), Ledger.balance(anAccount(AccountType.BANK), listOf(tx)))
    }

    @Test fun `credit-line cash advance is a transfer and touches no envelope`() {
        val outOfCredit = aTransaction(
            kind = TransactionKind.TRANSFER_OUT, amount = Money.ofPesos(1000), transferGroupId = "g",
            accountId = "card"
        )
        val intoCash = aTransaction(
            kind = TransactionKind.TRANSFER_IN, amount = Money.ofPesos(1000), transferGroupId = "g"
        )
        assertNull(Ledger.envelopeDelta(outOfCredit))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(outOfCredit))
        assertEquals(
            Money.ofPesos(-1000),
            Ledger.balance(anAccount(AccountType.CREDIT_LINE, id = "card"), listOf(outOfCredit))
        )
        assertNull(Ledger.envelopeDelta(intoCash))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(intoCash))
        assertEquals(Money.ofPesos(1000), Ledger.balance(anAccount(AccountType.BANK), listOf(intoCash)))
    }

    @Test fun `loan proceeds are ready to assign and not an envelope`() {
        val tx = aTransaction(kind = TransactionKind.LOAN_PROCEEDS, amount = Money.ofPesos(50000))
        assertNull(Ledger.envelopeDelta(tx))
        assertEquals(Money.ofPesos(50000), Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(50000), Ledger.balance(anAccount(AccountType.BANK), listOf(tx)))
    }

    @Test fun `card interest as posted debits the envelope and makes the credit balance more negative`() {
        val tx = aTransaction(
            kind = TransactionKind.EXPENSE, amount = Money.ofPesos(300), categoryId = "interest"
        )
        assertEquals(Money.ofPesos(-300), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(
            Money.ofPesos(-1300),
            Ledger.balance(anAccount(AccountType.CREDIT_LINE, opening = Money.ofPesos(-1000)), listOf(tx))
        )
    }

    @Test fun `adjustment increase touches the adjustment envelope only`() {
        val tx = aTransaction(
            kind = TransactionKind.ADJUSTMENT_INCREASE, amount = Money.ofPesos(30), categoryId = "adjust"
        )
        assertEquals(Money.ofPesos(30), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(30), Ledger.balance(anAccount(AccountType.BANK), listOf(tx)))
    }

    @Test fun `adjustment decrease touches the adjustment envelope only`() {
        val tx = aTransaction(
            kind = TransactionKind.ADJUSTMENT_DECREASE, amount = Money.ofPesos(30), categoryId = "adjust"
        )
        assertEquals(Money.ofPesos(-30), Ledger.envelopeDelta(tx))
        assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
        assertEquals(Money.ofPesos(-30), Ledger.balance(anAccount(AccountType.BANK), listOf(tx)))
    }

    @Test fun `balance sums signed deltas onto the opening balance`() {
        val txs = listOf(
            aTransaction(kind = TransactionKind.INCOME, amount = Money.ofPesos(5000)),
            aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofPesos(1200), categoryId = "food"),
        )
        assertEquals(Money.ofPesos(3800), Ledger.balance(anAccount(AccountType.EWALLET), txs))
        assertEquals(
            Money.ofPesos(-200),
            Ledger.balance(anAccount(AccountType.EWALLET, opening = Money.ofPesos(1000)), listOf(txs[1]))
        )
        assertEquals(
            Money.ofPesos(500),
            Ledger.balance(anAccount(AccountType.BANK, opening = Money.ofPesos(500)), emptyList())
        )
    }

    @Test fun `balance ignores transactions belonging to another account`() {
        val mine = aTransaction(kind = TransactionKind.INCOME, amount = Money.ofPesos(500))
        val theirs = aTransaction(kind = TransactionKind.INCOME, amount = Money.ofPesos(900), accountId = "other")
        assertEquals(Money.ofPesos(500), Ledger.balance(anAccount(AccountType.BANK), listOf(mine, theirs)))
    }

    @Test fun `balance fails closed on a kind the account type rejects`() {
        val tx = aTransaction(kind = TransactionKind.INCOME, amount = Money.ofPesos(1000))
        assertThrows(IllegalArgumentException::class.java) {
            Ledger.balance(anAccount(AccountType.CREDIT_LINE), listOf(tx))
        }
    }

    private fun anAccount(
        type: AccountType = AccountType.BANK,
        opening: Money = Money.ZERO,
        id: String = "a1",
    ): Account = Account(
        id = id,
        name = "Test account",
        type = type,
        openingBalance = opening,
        debtId = if (type.isCreditLine) "d1" else null,
        archived = false,
    )

    private fun aTransaction(
        kind: TransactionKind = TransactionKind.EXPENSE,
        amount: Money = Money.ofCentavos(100),
        categoryId: String? = null,
        transferGroupId: String? = null,
        accountId: String = "a1",
    ): Transaction = Transaction(
        id = "t1",
        accountId = accountId,
        kind = kind,
        amount = amount,
        date = LocalDate.of(2026, 12, 16),
        categoryId = categoryId,
        transferGroupId = transferGroupId,
        payee = "Store",
        note = null,
        createdAt = Instant.parse("2026-12-16T00:00:00Z"),
    )
}
