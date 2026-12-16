package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "allocation",
    primaryKeys = ["categoryId", "periodId"],
    indices = [Index(name = "idx_allocation_periodId", value = ["periodId"])],
)
data class AllocationEntity(
    val categoryId: String,
    val periodId: String,
    val assignedCentavos: Long,
)
