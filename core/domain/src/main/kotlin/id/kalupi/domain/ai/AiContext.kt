package id.kalupi.domain.ai

import id.kalupi.model.Money

/**
 * Data classes for AI context building.
 * 
 * All money amounts are Long centavos. No android imports.
 */
data class EnvelopeLine(
    val id: String,
    val name: String,
    val available: Money,
    val assigned: Money,
    val activity: Money
)

data class ObligationLine(
    val name: String,
    val amount: Money,
    val dueDay: Int
)

data class MarketLine(
    val name: String,
    val unit: String,
    val latest: Money?,
    val previous: Money?,
    val stale: Boolean
)

data class AiContext(
    val envelopes: List<EnvelopeLine>,
    val readyToAssign: Money,
    val netCashable: Money,
    val obligations: List<ObligationLine>,
    val market: List<MarketLine>
)
