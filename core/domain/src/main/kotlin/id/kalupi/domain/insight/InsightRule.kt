package id.kalupi.domain.insight

enum class Confidence { HIGH, LOW }

data class Insight(
    val id: String,
    val title: String,
    val explanation: String,
    val figures: List<String>,
    val confidence: Confidence,
)

interface InsightRule {
    fun evaluate(snapshot: FinancialSnapshot): Insight?
}
