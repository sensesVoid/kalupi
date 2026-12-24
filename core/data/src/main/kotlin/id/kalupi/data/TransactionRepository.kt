package id.kalupi.data

import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toTransaction
import id.kalupi.database.dao.AccountDao
import id.kalupi.database.dao.CategoryDao
import id.kalupi.database.dao.TransactionDao
import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Money
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import id.kalupi.model.SignRules
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class TransactionTotals(
    val count: Int,
    val income: Money,
    val expense: Money,
    val trailingExpense: Money,
)

data class MonthlyTransactionTotal(
    val month: YearMonth,
    val categoryId: String?,
    val kind: TransactionKind,
    val amount: Money,
)

class TransactionRepository(
    private val transactionDao: TransactionDao,
    private val accountDao: AccountDao,
    private val categoryDao: CategoryDao,
) {

    suspend fun add(transaction: Transaction) {
        val account = accountDao.byId(transaction.accountId)
        require(account != null) { "unknown account ${transaction.accountId}" }
        SignRules.validate(AccountType.valueOf(account.type), transaction.kind).getOrThrow()
        transactionDao.insert(transaction.toEntity())
    }

    suspend fun addTransfer(out: Transaction, into: Transaction) {
        require(out.kind == TransactionKind.TRANSFER_OUT) { "out must be TRANSFER_OUT" }
        require(into.kind == TransactionKind.TRANSFER_IN) { "into must be TRANSFER_IN" }
        require(out.amount == into.amount) { "amounts must be equal" }
        require(out.date == into.date) { "dates must be equal" }
        require(out.transferGroupId != null) { "transfer out requires a group id" }
        require(into.transferGroupId != null) { "transfer in requires a group id" }
        require(out.transferGroupId == into.transferGroupId) { "transfer groups must match" }
        require(out.accountId != into.accountId) { "must be different accounts" }
        transactionDao.insertPair(out.toEntity(), into.toEntity())
    }

    suspend fun update(tx: Transaction) {
        require(tx.kind != TransactionKind.TRANSFER_OUT && tx.kind != TransactionKind.TRANSFER_IN) {
            "edit a transfer by deleting and re-adding it"
        }
        val account = accountDao.byId(tx.accountId)
        require(account != null) { "unknown account ${tx.accountId}" }
        SignRules.validate(AccountType.valueOf(account.type), tx.kind).getOrThrow()
        transactionDao.update(
            id = tx.id,
            accountId = tx.accountId,
            kind = tx.kind.name,
            amountCentavos = tx.amount.centavos,
            categoryId = tx.categoryId,
            transferGroupId = tx.transferGroupId,
            payee = tx.payee,
            note = tx.note,
            txDate = tx.date.toString(),
            createdAt = tx.createdAt.toString(),
        )
    }

    suspend fun page(
        cursor: TransactionCursor?,
        limit: Int = 50,
        dateFrom: LocalDate? = null,
        dateTo: LocalDate? = null,
        minAmount: Money? = null,
        maxAmount: Money? = null,
        categoryId: String? = null,
        accountId: String? = null,
        kind: TransactionKind? = null,
    ): List<Transaction> =
        transactionDao.page(
            beforeDate = cursor?.date?.toString(),
            beforeCreatedAt = cursor?.createdAt?.toString(),
            beforeId = cursor?.id,
            dateFrom = dateFrom?.toString(),
            dateTo = dateTo?.toString(),
            minAmountCentavos = minAmount?.centavos,
            maxAmountCentavos = maxAmount?.centavos,
            categoryId = categoryId,
            accountId = accountId,
            kind = kind?.name,
            limit = limit,
        ).map { it.toTransaction() }

    data class TransactionCursor(val date: LocalDate, val createdAt: Instant, val id: String)

    // Display names for the activity rows; ids stay the stable reference.
    suspend fun accountNames(): Map<String, String> =
        accountDao.all().associate { it.id to it.name }

    suspend fun categoryNames(): Map<String, String> =
        categoryDao.all().associate { it.id to it.name }

    suspend fun transactionsFor(categoryId: String, from: LocalDate, to: LocalDate): List<Transaction> =
        transactionDao.transactionsFor(categoryId, from.toString(), to.toString()).map { it.toTransaction() }

    suspend fun delete(id: String) {
        transactionDao.deleteById(id)
    }

    suspend fun latestAccountId(): String? = transactionDao.latestAccountId()

    // Aggregate reads for Insights: one grouped query instead of paging 100k rows.
    fun observeInsightTotals(trailingFrom: LocalDate, trailingTo: LocalDate): Flow<TransactionTotals> =
        transactionDao.observeKindTotals(trailingFrom.toString(), trailingTo.toString()).map { rows ->
            val income = rows.firstOrNull { it.kind == TransactionKind.INCOME.name }
            val expense = rows.firstOrNull { it.kind == TransactionKind.EXPENSE.name }
            TransactionTotals(
                count = rows.sumOf { it.rowCount },
                income = Money.ofCentavos(income?.centavos ?: 0L),
                expense = Money.ofCentavos(expense?.centavos ?: 0L),
                trailingExpense = Money.ofCentavos(expense?.trailingCentavos ?: 0L),
            )
        }

    fun observeMonthlyTotals(from: LocalDate, until: LocalDate): Flow<List<MonthlyTransactionTotal>> =
        transactionDao.observeMonthlyTotals(from.toString(), until.toString()).map { rows ->
            rows.map { row ->
                MonthlyTransactionTotal(
                    month = YearMonth.parse(row.month),
                    categoryId = row.categoryId,
                    kind = TransactionKind.valueOf(row.kind),
                    amount = Money.ofCentavos(row.centavos),
                )
            }
        }

    fun observeUsedCategoryIds(): Flow<Set<String>> =
        transactionDao.observeUsedCategoryIds().map { it.toSet() }
}
