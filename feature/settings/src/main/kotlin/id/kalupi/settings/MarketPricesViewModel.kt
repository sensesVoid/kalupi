package id.kalupi.settings

import id.kalupi.data.MarketItem
import id.kalupi.data.MarketRepository
import id.kalupi.model.MarketProduct
import id.kalupi.model.Money
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class MarketPricesViewModel(
    private val repository: MarketRepository,
    private val now: () -> Instant = { Instant.now() },
) {

    val state: Flow<List<MarketItem>> = repository.observeBasket()

    suspend fun addProduct(name: String, category: String, unit: String) {
        repository.addProduct(
            MarketProduct(
                id = "mkt-${UUID.randomUUID()}",
                name = name.trim(),
                category = category,
                unit = unit.trim(),
            ),
        )
    }

    suspend fun recordPrice(productId: String, price: Money, source: String) {
        repository.record(productId, price, source.trim().ifBlank { "Manual" }, now())
    }

    suspend fun removeProduct(id: String) {
        repository.removeProduct(id)
    }
}
