package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import id.kalupi.database.entity.DebtEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtDao {

    // Upsert so re-adding a debt replaces its row (e.g. editing a credit line's terms).
    @Upsert
    suspend fun insert(debt: DebtEntity)

    @Query("SELECT * FROM debt ORDER BY id")
    fun observeAll(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debt ORDER BY id")
    suspend fun all(): List<DebtEntity>

    @Query("SELECT * FROM debt WHERE id = :id")
    suspend fun byId(id: String): DebtEntity?

    @Query("DELETE FROM debt")
    suspend fun deleteAll()
}
