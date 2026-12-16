package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val envelopeType: String,
    val group: String,
    val rolloverEnabled: Boolean,
    val archived: Boolean,
    val goalTargetCentavos: Long?,
    val goalDate: String?,
)
