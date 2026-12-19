package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "market_price",
    foreignKeys = [
        ForeignKey(
            entity = MarketProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(
            name = "idx_market_price_productId_observedAt",
            value = ["productId", "observedAt"],
            orders = [Index.Order.ASC, Index.Order.DESC],
        ),
    ],
)
data class MarketPriceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: String,
    val centavos: Long,
    val source: String,
    val observedAt: Long,
) {
    // shortcut: Room 2.6.1 cannot emit a CHECK constraint, so this init is the boundary,
    // as on TransactionEntity.
    init {
        require(centavos > 0) { "market price must be positive" }
    }
}
