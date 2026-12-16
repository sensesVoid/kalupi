package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.TransactionEntity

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
}
