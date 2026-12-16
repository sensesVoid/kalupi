package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "account")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val openingBalanceCentavos: Long,
    val debtId: String?,
    val archived: Boolean,
)
