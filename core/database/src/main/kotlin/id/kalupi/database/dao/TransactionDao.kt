package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

data class CategoryEnvelopeTotal(val categoryId: String, val centavos: Long)

data class CategoryAmount(val categoryId: String, val centavos: Long)

data class InvalidTransactionRow(
    val id: String,
    val accountId: String,
    val kind: String,
)

data class KindTotal(
    val kind: String,
    val centavos: Long,
    val rowCount: Int,
    val trailingCentavos: Long,
)

data class MonthlyCategoryKindTotal(
    val month: String,
    val categoryId: String?,
    val kind: String,
    val centavos: Long,
)

@Dao
interface TransactionDao {

    @Insert
    suspend fun insert(transaction: TransactionEntity)

    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Query(
        """
        SELECT * FROM txn
        WHERE categoryId = :categoryId AND date >= :from AND date <= :to
        ORDER BY date, createdAt
        """,
    )
    suspend fun transactionsFor(categoryId: String, from: String, to: String): List<TransactionEntity>

    @Query(
        """
        SELECT * FROM txn
        WHERE (:beforeDate IS NULL OR date < :beforeDate OR (date = :beforeDate AND (createdAt < :beforeCreatedAt OR (createdAt = :beforeCreatedAt AND id < :beforeId))))
        AND (:dateFrom IS NULL OR date >= :dateFrom)
        AND (:dateTo IS NULL OR date <= :dateTo)
        AND (:minAmountCentavos IS NULL OR amountCentavos >= :minAmountCentavos)
        AND (:maxAmountCentavos IS NULL OR amountCentavos <= :maxAmountCentavos)
        AND (:categoryId IS NULL OR categoryId = :categoryId)
        AND (:accountId IS NULL OR accountId = :accountId)
        AND (:kind IS NULL OR kind = :kind)
        ORDER BY date DESC, createdAt DESC, id DESC LIMIT :limit
        """,
    )
    suspend fun page(
        beforeDate: String?,
        beforeCreatedAt: String?,
        beforeId: String?,
        dateFrom: String? = null,
        dateTo: String? = null,
        minAmountCentavos: Long? = null,
        maxAmountCentavos: Long? = null,
        categoryId: String? = null,
        accountId: String? = null,
        kind: String? = null,
        limit: Int,
    ): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM txn")
    suspend fun count(): Int

    @Query("SELECT accountId FROM txn ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun latestAccountId(): String?

    @Query("SELECT * FROM txn ORDER BY date, createdAt, id")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM txn ORDER BY date, createdAt, id")
    suspend fun all(): List<TransactionEntity>

    // Envelope activity mirrors Ledger.envelopeDelta; every kind is listed explicitly so a new
    // kind fails closed in the validation query below instead of slipping into an else.
    @Query(
        """
        SELECT categoryId AS categoryId,
               SUM(
                   CASE kind
                       WHEN 'EXPENSE' THEN -amountCentavos
                       WHEN 'DEBT_PAYMENT' THEN -amountCentavos
                       WHEN 'ADJUSTMENT_DECREASE' THEN -amountCentavos
                       WHEN 'REFUND' THEN amountCentavos
                       WHEN 'ADJUSTMENT_INCREASE' THEN amountCentavos
                       ELSE 0
                   END
               ) AS centavos
        FROM txn
        WHERE categoryId IS NOT NULL
        GROUP BY categoryId
        """,
    )
    fun observeEnvelopeTotals(): Flow<List<CategoryEnvelopeTotal>>

    @Query(
        """
        SELECT categoryId AS categoryId, SUM(amountCentavos) AS centavos
        FROM txn
        WHERE kind = 'EXPENSE' AND date >= :dateFrom AND date <= :dateTo
          AND categoryId IS NOT NULL
        GROUP BY categoryId
        """,
    )
    fun observeExpenseByCategory(dateFrom: String, dateTo: String): Flow<List<CategoryAmount>>

    // Index-only probe: the accountId prefix of the covering index answers this without
    // touching table rows. The caller compares it against the known account ids.
    @Query("SELECT DISTINCT accountId FROM txn")
    fun observeUsedAccountIds(): Flow<List<String>>

    // Starts from the (tiny) account table so ledgers with no credit line never scan txn.
    @Query(
        """
        SELECT t.id AS id, t.accountId AS accountId, t.kind AS kind
        FROM account AS a
        JOIN txn AS t ON t.accountId = a.id
        WHERE a.type = 'CREDIT_LINE'
          AND t.kind IN ('INCOME', 'LOAN_PROCEEDS', 'DEBT_PAYMENT')
        LIMIT 1
        """,
    )
    fun observeInvalidCreditLineTransaction(): Flow<List<InvalidTransactionRow>>

    // Finds any kind outside the nine enum names by probing the gaps between the sorted
    // valid names on the kind-leading index. Every arm is an index range seek, so the probe
    // costs no table or index scan even at 100k rows. Keep the OR arms in sync with
    // TransactionKind when a new kind is added.
    @Query(
        """
        SELECT kind FROM txn INDEXED BY idx_txn_kind_date_amount
        WHERE kind < 'ADJUSTMENT_DECREASE'
           OR (kind > 'ADJUSTMENT_DECREASE' AND kind < 'ADJUSTMENT_INCREASE')
           OR (kind > 'ADJUSTMENT_INCREASE' AND kind < 'DEBT_PAYMENT')
           OR (kind > 'DEBT_PAYMENT' AND kind < 'EXPENSE')
           OR (kind > 'EXPENSE' AND kind < 'INCOME')
           OR (kind > 'INCOME' AND kind < 'LOAN_PROCEEDS')
           OR (kind > 'LOAN_PROCEEDS' AND kind < 'REFUND')
           OR (kind > 'REFUND' AND kind < 'TRANSFER_IN')
           OR (kind > 'TRANSFER_IN' AND kind < 'TRANSFER_OUT')
           OR kind > 'TRANSFER_OUT'
        LIMIT 1
        """,
    )
    fun observeInvalidKinds(): Flow<List<String>>

    @Query(
        """
        SELECT kind AS kind,
               SUM(amountCentavos) AS centavos,
               COUNT(*) AS rowCount,
               SUM(
                   CASE
                       WHEN kind = 'EXPENSE' AND date >= :trailingFrom AND date <= :trailingTo
                       THEN amountCentavos
                       ELSE 0
                   END
               ) AS trailingCentavos
        FROM txn
        GROUP BY kind
        """,
    )
    fun observeKindTotals(trailingFrom: String, trailingTo: String): Flow<List<KindTotal>>

    @Query(
        """
        SELECT substr(date, 1, 7) AS month,
               categoryId AS categoryId,
               kind AS kind,
               SUM(amountCentavos) AS centavos
        FROM txn
        WHERE date >= :fromDate AND date < :untilDate
          AND kind IN ('INCOME', 'EXPENSE')
        GROUP BY substr(date, 1, 7), categoryId, kind
        """,
    )
    fun observeMonthlyTotals(fromDate: String, untilDate: String): Flow<List<MonthlyCategoryKindTotal>>

    @Query("SELECT DISTINCT categoryId FROM txn WHERE categoryId IS NOT NULL")
    fun observeUsedCategoryIds(): Flow<List<String>>

    @Insert
    suspend fun insertPair(out: TransactionEntity, into: TransactionEntity)

    @Query("DELETE FROM txn WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM txn WHERE importBatchId = :batchId ORDER BY date, createdAt, id")
    suspend fun byImportBatch(batchId: String): List<TransactionEntity>

    @Query("DELETE FROM txn WHERE importBatchId = :batchId")
    suspend fun deleteByImportBatch(batchId: String): Int

    @Query("DELETE FROM txn")
    suspend fun deleteAll()

    @Query("UPDATE txn SET accountId = :accountId, kind = :kind, amountCentavos = :amountCentavos, date = :txDate, categoryId = :categoryId, transferGroupId = :transferGroupId, payee = :payee, note = :note, createdAt = :createdAt WHERE id = :id")
    suspend fun update(
        id: String,
        accountId: String,
        kind: String,
        amountCentavos: Long,
        categoryId: String?,
        transferGroupId: String?,
        payee: String,
        note: String?,
        txDate: String,
        createdAt: String,
    )
}