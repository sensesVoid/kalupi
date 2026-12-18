package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "debt")
data class DebtEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isCreditLine: Boolean,
    val openingBalanceCentavos: Long?,
    val annualRate: Int?,
    val termPeriods: Int?,
    val fixedPaymentCentavos: Long?,
    val minimumPaymentCentavos: Long?,
    val dueDay: Int?,
)
