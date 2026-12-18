package id.kalupi.data

import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.domain.importing.ImportMapping
import id.kalupi.domain.importing.AmountFormat
import id.kalupi.domain.importing.DateFormats
import id.kalupi.domain.importing.SignRule
import id.kalupi.model.Money
import id.kalupi.model.SignRules
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import androidx.room.withTransaction

data class ImportCandidate(
    val date: LocalDate,
    val amount: Money,
    val payee: String,
    val isDuplicate: Boolean
)

class ImportRepository(private val database: KalupiDatabase) {

    /** Preview import candidates from CSV rows.
     *  Skips rows shorter than needed columns or whose date/amount parse to null.
     *  Apply mapping.signRule (NEGATE flips the parsed amount).
     *  payee = description column's text, blank when none.
     *  isDuplicate = existing transaction on same account has same date, signed amount, and payee.
     *  Existing rows are read once via transactionDao.all(), not per row.
     */
    suspend fun preview(
        rows: List<List<String>>,
        mapping: ImportMapping,
        accountId: String
    ): List<ImportCandidate> {
        val allTxns = database.transactionDao().all()
        // Build a set of (date string, signed amount in centavos, payee) for the given account
        val existing: Set<Triple<String, Long, String>> = allTxns
            .filter { it.accountId == accountId }
            .map { txn ->
                // Same polarity rule as the ledger: the kind alone decides the sign.
                val signedCents = txn.amountCentavos * SignRules.direction(TransactionKind.valueOf(txn.kind))
                Triple(txn.date, signedCents, txn.payee)
            }
            .toSet()

        val signRule = mapping.signRule
        val result = mutableListOf<ImportCandidate>()

        for (row in rows) {
            // skip rows that don't have enough columns for date and amount
            if (row.size <= mapping.dateColumn || row.size <= mapping.amountColumn) {
                continue
            }

            val dateText = row[mapping.dateColumn]
            val amountText = row[mapping.amountColumn]
            val payeeText = mapping.descriptionColumn?.let { col ->
                if (col < row.size) row[col] else ""
            } ?: ""

            // parse date
            val date = DateFormats.parse(dateText, mapping.dateFormat)
            if (date == null) continue

            // parse amount
            val parsedAmount = AmountFormat.parse(amountText)
            if (parsedAmount == null) continue

            val amount = when (signRule) {
                SignRule.NEGATE -> parsedAmount.unaryMinus()
                SignRule.AS_IS -> parsedAmount
            }
            // A zero row cannot become a transaction (amount must be positive) and is not money.
            if (amount.isZero()) continue

            val payee = payeeText

            // check duplicate: same date, signed amount, and payee on this account
            val signedAmountKey = amount.centavos
            val isDup = existing.contains(
                Triple(date.toString(), signedAmountKey, payee)
            )

            result.add(ImportCandidate(date = date, amount = amount, payee = payee, isDuplicate = isDup))
        }

        return result
    }

    /** Commit non-duplicate candidates as transactions in one database transaction.
     *  kind = EXPENSE when amount is negative else INCOME.
     *  amountCentavos = abs(amount).
     *  categoryId = given category for EXPENSE, null for INCOME.
     *  Requires non-null categoryId when any candidate is an expense.
     *  Returns the number of inserted rows.
     */
    suspend fun commit(
        batchId: String,
        candidates: List<ImportCandidate>,
        accountId: String,
        categoryId: String?,
        now: Instant,
    ): Int {
        // Validate: if any candidate is an expense (amount < 0), categoryId must be non-null
        val hasExpense = candidates.any { it.amount.isNegative() }
        if (hasExpense && categoryId == null) {
            throw IllegalArgumentException(
                "categoryId must be provided when committing expense transactions"
            )
        }

        return database.withTransaction {
            var inserted = 0

            for (candidate in candidates) {
                if (candidate.isDuplicate) continue

                val kind = if (candidate.amount.isNegative()) TransactionKind.EXPENSE.name else TransactionKind.INCOME.name
                val amountCentavos = if (candidate.amount.isNegative()) -candidate.amount.centavos else candidate.amount.centavos

                val entity = TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    kind = kind,
                    amountCentavos = amountCentavos,
                    date = candidate.date.toString(),
                    categoryId = if (kind == TransactionKind.EXPENSE.name) categoryId else null,
                    transferGroupId = null,
                    payee = candidate.payee,
                    note = null,
                    createdAt = now.toString(),
                    importBatchId = batchId,
                )

                database.transactionDao().insert(entity)
                inserted++
            }

            inserted
        }
    }

    /** Reverse: delete all transactions belonging to the given import batch. */
    suspend fun reverse(batchId: String): Int {
        return database.withTransaction {
            database.transactionDao().deleteByImportBatch(batchId)
        }
    }
}