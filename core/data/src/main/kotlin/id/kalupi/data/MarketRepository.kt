package id.kalupi.data

import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toMarketPrice
import id.kalupi.data.mapper.toMarketProduct
import id.kalupi.database.dao.MarketPriceDao
import id.kalupi.database.dao.MarketProductDao
import id.kalupi.model.MarketPrice
import id.kalupi.model.MarketProduct
import id.kalupi.model.Money
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

// One basket row: the product, its newest observation and the one before it, and whether
// that newest observation has gone stale (no price yet counts as unavailable, not stale).
data class MarketItem(
    val product: MarketProduct,
    val latest: Money?,
    val previous: Money?,
    val observedAt: Instant?,
    val stale: Boolean,
)

class MarketRepository(
    private val productDao: MarketProductDao,
    private val priceDao: MarketPriceDao,
    private val clock: () -> Instant = { Instant.now() },
) {

    fun observeBasket(): Flow<List<MarketItem>> =
        combine(productDao.observeAll(), priceDao.observeAll()) { products, prices ->
            // observeAll is newest-first per product, so each group is already latest, previous, ...
            val historyByProduct = prices.groupBy { it.productId }.mapValues { (_, rows) ->
                rows.map { it.toMarketPrice() }
            }
            val staleBefore = clock().minus(STALE_AFTER)
            products.map { entity ->
                val history = historyByProduct[entity.id].orEmpty()
                val latest = history.firstOrNull()
                MarketItem(
                    product = entity.toMarketProduct(),
                    latest = latest?.centavos,
                    previous = history.getOrNull(1)?.centavos,
                    observedAt = latest?.observedAt,
                    stale = latest != null && latest.observedAt.isBefore(staleBefore),
                )
            }
        }

    suspend fun addProduct(product: MarketProduct) {
        productDao.upsert(product.toEntity())
    }

    suspend fun record(productId: String, centavos: Money, source: String, observedAt: Instant) {
        // MarketPrice is the validated boundary: a non-positive price never reaches the table.
        priceDao.insert(MarketPrice(productId, centavos, source, observedAt).toEntity())
    }

    suspend fun removeProduct(id: String) {
        productDao.delete(id)
    }

    private companion object {
        val STALE_AFTER: Duration = Duration.ofDays(30)
    }
}
