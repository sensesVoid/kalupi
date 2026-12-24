package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.MarketPriceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MarketPriceDao {

    @Insert
    suspend fun insert(price: MarketPriceEntity)

    // Newest observation first; id breaks same-instant ties toward the later recording.
    @Query("SELECT * FROM market_price WHERE productId = :productId ORDER BY observedAt DESC, id DESC LIMIT 1")
    fun observeLatestFor(productId: String): Flow<MarketPriceEntity?>

    @Query("SELECT * FROM market_price WHERE productId = :productId ORDER BY observedAt DESC, id DESC LIMIT 1")
    suspend fun latestFor(productId: String): MarketPriceEntity?

    @Query("SELECT * FROM market_price WHERE productId = :productId ORDER BY observedAt DESC, id DESC")
    fun observeAllFor(productId: String): Flow<List<MarketPriceEntity>>

    @Query("SELECT * FROM market_price ORDER BY productId, observedAt DESC, id DESC")
    fun observeAll(): Flow<List<MarketPriceEntity>>

    @Query("SELECT COUNT(*) FROM market_price")
    suspend fun count(): Int

    @Query("SELECT * FROM market_price ORDER BY id")
    suspend fun all(): List<MarketPriceEntity>

    @Query("DELETE FROM market_price")
    suspend fun deleteAll()
}
