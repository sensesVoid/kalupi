package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "market_product",
    indices = [Index(name = "idx_market_product_name", value = ["name"])],
)
data class MarketProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val unit: String,
)
