package id.kalupi.model

import java.time.Instant

// A basket entry the user watches (PRD §5.6). Category is one of the PRD's initial categories.
data class MarketProduct(
    val id: String,
    val name: String,
    val category: String,
    val unit: String,
) {
    init {
        require(id.isNotBlank()) { "product id must not be blank" }
        require(name.isNotBlank()) { "product name must not be blank" }
        require(category in CATEGORIES) { "unknown market category: '$category'" }
        require(unit.isNotBlank()) { "product unit must not be blank" }
    }

    companion object {
        val CATEGORIES: List<String> = listOf(
            "Rice", "Meat", "Poultry", "Fish", "Vegetables", "Fruits", "Eggs",
            "Cooking oil", "Sugar", "Milk", "Fuel", "Other",
        )
    }
}

// One user-submitted observation of a product's price; source names where it was seen.
data class MarketPrice(
    val productId: String,
    val centavos: Money,
    val source: String,
    val observedAt: Instant,
) {
    init {
        require(productId.isNotBlank()) { "product id must not be blank" }
        require(centavos > Money.ZERO) { "market price must be positive" }
        require(source.isNotBlank()) { "price source must not be blank" }
    }
}
