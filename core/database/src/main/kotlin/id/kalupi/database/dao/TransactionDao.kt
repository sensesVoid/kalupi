package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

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