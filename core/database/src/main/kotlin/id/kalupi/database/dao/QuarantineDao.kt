package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.QuarantineEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuarantineDao {

    @Insert
    suspend fun insert(quarantine: QuarantineEntity)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM quarantine " +
            "WHERE packageName = :packageName AND rawText = :rawText AND postedAt = :postedAt)",
    )
    suspend fun exists(packageName: String, rawText: String, postedAt: Long): Boolean

    @Query("SELECT * FROM quarantine WHERE status = 'PENDING' ORDER BY postedAt DESC")
    fun observePending(): Flow<List<QuarantineEntity>>

    @Query("SELECT * FROM quarantine WHERE status = 'PENDING'")
    suspend fun pending(): List<QuarantineEntity>

    @Query("SELECT * FROM quarantine WHERE id = :id")
    suspend fun byId(id: String): QuarantineEntity?

    @Query("UPDATE quarantine SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    @Query("SELECT COUNT(*) FROM quarantine")
    suspend fun count(): Int
}
