package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import id.kalupi.database.entity.PayScheduleEntity

@Dao
interface PayScheduleDao {

    @Insert
    suspend fun insert(paySchedule: PayScheduleEntity)
}
