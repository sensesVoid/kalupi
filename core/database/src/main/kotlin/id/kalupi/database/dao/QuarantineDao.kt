package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.kalupi.database.entity.QuarantineEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuarantineDao {

    // IGNORE makes the (package, text, time) dedupe index atomic: -1 means a duplicate was skipped.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(quarantine: QuarantineEntity): Long

    @Query("SELECT * FROM quarantine WHERE status = 'PENDING' ORDER BY postedAt DESC")
    fun observePending(): Flow<List<QuarantineEntity>>

    @Query("SELECT * FROM quarantine ORDER BY postedAt, id")
    suspend fun all(): List<QuarantineEntity>

    @Query("SELECT * FROM quarantine WHERE id = :id")
    suspend fun byId(id: String): QuarantineEntity?

    // Pending-only, so a late ignore (or confirm) can never overwrite a settled row.
    @Query("UPDATE quarantine SET status = :status WHERE id = :id AND status = 'PENDING'")
    suspend fun setStatus(id: String, status: String)

    @Query("DELETE FROM quarantine")
    suspend fun deleteAll()
}
