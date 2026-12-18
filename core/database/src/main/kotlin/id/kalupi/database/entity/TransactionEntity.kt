package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "txn",
    indices = [
        Index(name = "idx_txn_accountId", value = ["accountId"]),
        Index(name = "idx_txn_categoryId", value = ["categoryId"]),
        Index(name = "idx_txn_date", value = ["date"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val kind: String,
    val amountCentavos: Long,
    val date: String,
    val categoryId: String?,
    val transferGroupId: String?,
    val payee: String,
    val note: String?,
    val createdAt: String,
    val importBatchId: String? = null,
) {
    // shortcut: Room 2.6.1 cannot emit CHECK(amountCentavos > 0), so this init is the boundary;
    // move it into the schema if Room gains CHECK support.
    init {
        require(amountCentavos > 0) { "transaction amount must be positive" }
    }
}
