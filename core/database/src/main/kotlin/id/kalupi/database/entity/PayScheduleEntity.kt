package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pay_schedule")
data class PayScheduleEntity(
    @PrimaryKey val id: String,
    val frequency: String,
    val anchorDay1: Int,
    val anchorDay2: Int?,
    val effectiveFrom: String,
)
