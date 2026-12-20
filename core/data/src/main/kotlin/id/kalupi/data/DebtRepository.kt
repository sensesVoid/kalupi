package id.kalupi.data

import androidx.room.withTransaction
import id.kalupi.data.mapper.toDebt
import id.kalupi.data.mapper.toDebtPayment
import id.kalupi.data.mapper.toEntity
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.dao.DebtDao
import id.kalupi.database.dao.DebtPaymentDao
import id.kalupi.model.Debt
import id.kalupi.model.DebtPayment
import id.kalupi.model.Money
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

// Persistence and mapping only; debt maths lives in core:domain (controller ruling P1).
class DebtRepository(
    private val debtDao: DebtDao,
    private val debtPaymentDao: DebtPaymentDao,
    private val transactionRepository: TransactionRepository,
    private val database: KalupiDatabase,
) {

    fun observeDebts(): Flow<List<Debt>> = debtDao.observeAll().map { rows -> rows.map { it.toDebt() } }

    suspend fun debts(): List<Debt> = debtDao.all().map { it.toDebt() }

    suspend fun payments(): List<DebtPayment> = debtPaymentDao.all().map { it.toDebtPayment() }

    suspend fun add(debt: Debt) {
        debtDao.insert(debt.toEntity())
    }

    suspend fun recordPayment(payment: DebtPayment) {
        debtPaymentDao.insert(payment.toEntity())
    }

    /**
     * Card payment: transfers `amount` from `fromAccountId` to `cardAccountId`
     * as a TRANSFER pair, then records a DebtPayment row.
     * Validates up front: account ids differ, the debt exists, amount > 0.
     */
    suspend fun payCreditLine(
        fromAccountId: String,
        cardAccountId: String,
        debtId: String,
        amount: Money,
        principal: Money,
        interest: Money,
        date: LocalDate,
        now: Instant,
    ): DebtPayment {
        // Validate up front
        require(fromAccountId != cardAccountId) { "fromAccountId and cardAccountId must differ" }
        require(debtDao.byId(debtId) != null) { "debt $debtId does not exist" }
        require(amount > Money.ZERO) { "amount must be positive" }
        // Fail before any write, not only when DebtPayment is constructed mid-transaction.
        require(principal + interest == amount) { "principal plus interest must equal the amount" }

        return database.withTransaction {
            // Generate a shared transfer group ID
            val transferGroupId = UUID.randomUUID().toString()

            // Create TRANSFER_OUT transaction on fromAccountId
            val transferOut = Transaction(
                id = UUID.randomUUID().toString(),
                accountId = fromAccountId,
                kind = TransactionKind.TRANSFER_OUT,
                amount = amount,
                date = date,
                categoryId = null,
                transferGroupId = transferGroupId,
                payee = "",
                note = null,
                createdAt = now,
            )

            // Create TRANSFER_IN transaction on cardAccountId
            val transferIn = Transaction(
                id = UUID.randomUUID().toString(),
                accountId = cardAccountId,
                kind = TransactionKind.TRANSFER_IN,
                amount = amount,
                date = date,
                categoryId = null,
                transferGroupId = transferGroupId,
                payee = "",
                note = null,
                createdAt = now,
            )

            // Write the transfer pair atomically
            transactionRepository.addTransfer(transferOut, transferIn)

            // Create and insert the DebtPayment row
            // DebtPayment init enforces principal + interest == amount
            val debtPayment = DebtPayment(
                id = UUID.randomUUID().toString(),
                debtId = debtId,
                amount = amount,
                principal = principal,
                interest = interest,
                date = date,
                transactionId = transferOut.id,
            )

            debtPaymentDao.insert(debtPayment.toEntity())

            // Return the saved DebtPayment (converted from entity)
            debtPayment
        }
    }

    /**
     * Term loan payment: writes an EXPENSE on the asset account with the
     * DEBT_SERVICE category, then records a DebtPayment row.
     */
    suspend fun payTermLoan(
        debtId: String,
        accountId: String,
        debtServiceCategoryId: String,
        amount: Money,
        principal: Money,
        interest: Money,
        date: LocalDate,
        now: Instant,
    ): DebtPayment {
        require(amount > Money.ZERO) { "amount must be positive" }
        // Fail before any write, not only when DebtPayment is constructed mid-transaction.
        require(principal + interest == amount) { "principal plus interest must equal the amount" }

        return database.withTransaction {
            // Create EXPENSE transaction on the asset account with DEBT_SERVICE category
            val expense = Transaction(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                kind = TransactionKind.EXPENSE,
                amount = amount,
                date = date,
                categoryId = debtServiceCategoryId,
                transferGroupId = null,
                payee = "",
                note = null,
                createdAt = now,
            )

            // Write the expense row
            transactionRepository.add(expense)

            // Create and insert the DebtPayment row
            val debtPayment = DebtPayment(
                id = UUID.randomUUID().toString(),
                debtId = debtId,
                amount = amount,
                principal = principal,
                interest = interest,
                date = date,
                transactionId = expense.id,
            )

            debtPaymentDao.insert(debtPayment.toEntity())

            // Return the saved DebtPayment (converted from entity)
            debtPayment
        }
    }
}
