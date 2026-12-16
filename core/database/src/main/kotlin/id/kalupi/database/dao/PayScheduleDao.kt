package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.PayScheduleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PayScheduleDao {

    @Insert
    suspend fun insert(paySchedule: PayScheduleEntity)

    @Query("SELECT * FROM pay_schedule ORDER BY effectiveFrom, id")
    fun observeAll(): Flow<List<PayScheduleEntity>>
}
