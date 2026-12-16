package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.AllocationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AllocationDao {

    @Insert
    suspend fun insert(allocation: AllocationEntity)

    @Insert
    suspend fun insertAll(allocations: List<AllocationEntity>)

    // Period ids are ISO start dates, so TEXT ordering is chronological ordering.
    @Query("SELECT * FROM allocation WHERE periodId <= :periodId ORDER BY periodId, categoryId")
    suspend fun allocationsUpTo(periodId: String): List<AllocationEntity>

    @Query("SELECT * FROM allocation ORDER BY periodId, categoryId")
    fun observeAll(): Flow<List<AllocationEntity>>
}
