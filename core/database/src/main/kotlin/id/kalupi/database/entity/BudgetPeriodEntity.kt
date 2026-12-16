package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "budget_period")
data class BudgetPeriodEntity(
    // id is the ISO start date, mirroring BudgetPeriod.id.
    @PrimaryKey val id: String,
    val start: String,
    val end: String,
    val index: Int,
    val closedAt: String? = null,
)
