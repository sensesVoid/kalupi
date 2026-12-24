package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import id.kalupi.database.entity.MarketProductEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MarketProductDao {

    @Upsert
    suspend fun upsert(product: MarketProductEntity)

    @Query("SELECT * FROM market_product ORDER BY name")
    fun observeAll(): Flow<List<MarketProductEntity>>

    @Query("SELECT * FROM market_product ORDER BY id")
    suspend fun all(): List<MarketProductEntity>

    @Query("SELECT * FROM market_product WHERE id = :id")
    suspend fun byId(id: String): MarketProductEntity?

    @Query("DELETE FROM market_product WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM market_product")
    suspend fun deleteAll()
}
