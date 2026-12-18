package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "debt_payment",
    indices = [Index(name = "idx_debt_payment_debtId", value = ["debtId"])],
)
data class DebtPaymentEntity(
    @PrimaryKey val id: String,
    val debtId: String,
    val amountCentavos: Long,
    val principalCentavos: Long,
    val interestCentavos: Long,
    val date: String,
    val transactionId: String,
)
