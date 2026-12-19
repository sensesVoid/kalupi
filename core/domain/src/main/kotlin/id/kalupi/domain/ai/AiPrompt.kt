package id.kalupi.domain.ai

import id.kalupi.model.Money

/**
 * Builds the [LlmMessage] payload for the AI advisor.
 *
 * The system message pins the rules: propose only, never invent figures or ids, integer centavos,
 * JSON only, at most five suggestions, no investment advice.
 */
object AiPrompt {

    private const val CENTAVOS_PER_PESO = 100L

    private val SYSTEM_MESSAGE = """
        You are a financial advisor for Kalupi. Propose budget adjustments from the given context.

        Rules:
        - Propose only. Never claim to have changed any budget, envelope or record.
        - Never invent figures or envelope ids. Use only the ids in the user context.
        - Amounts are integer centavos (1 peso = 100 centavos).
        - Answer with JSON only: one object whose single key "suggestions" holds an array of at most
          5 suggestion objects.
        - Each suggestion has: title, rationale, action, figure, and the ids its action needs.
        - No investment advice ever.
        - The deterministic financial engine is the source of truth; your output is a proposal the
          user confirms.

        Actions:
        - NONE: no change needed.
        - ASSIGN(categoryId, amount): assign amount centavos to the category.
        - MOVE(fromCategoryId, toCategoryId, amount): move amount centavos between categories.
        - COVER(categoryId, fromCategoryId): cover a shortfall in categoryId from fromCategoryId.

        JSON Schema:
        {
          "suggestions": [
            {
              "title": "...",
              "rationale": "...",
              "action": "NONE|ASSIGN|MOVE|COVER",
              "figure": <int centavos>,
              "categoryId": "...",
              "fromCategoryId": "...",
              "toCategoryId": "..."
            }
          ]
        }
    """.trimIndent()

    fun build(context: AiContext): List<LlmMessage> = listOf(
        LlmMessage(role = LlmRole.SYSTEM, content = SYSTEM_MESSAGE),
        LlmMessage(role = LlmRole.USER, content = userMessage(context)),
    )

    private fun userMessage(context: AiContext): String = buildString {
        appendLine("AI Context for budget advisory:")
        appendLine()
        appendLine("ENVELOPES (id, name, available centavos, assigned centavos, activity centavos):")
        context.envelopes.forEach { appendLine(envelopeLine(it)) }
        appendLine()
        appendLine("READY TO ASSIGN: ${moneyText(context.readyToAssign)}")
        appendLine("NET CASHABLE: ${moneyText(context.netCashable)}")
        appendLine()
        appendLine("OBLIGATIONS (name, amount centavos, dueDay):")
        context.obligations.forEach { appendLine(obligationLine(it)) }
        appendLine()
        appendLine("MARKET LINES (name, unit, latest centavos, previous centavos, stale):")
        context.market.forEach { appendLine(marketLine(it)) }
        appendLine()
        appendLine("Propose adjustments as JSON suggestions only. No prose outside the JSON.")
    }

    private fun envelopeLine(line: EnvelopeLine): String =
        "id=${line.id}, name=${line.name}, available=${line.available.centavos}¢, " +
            "assigned=${line.assigned.centavos}¢, activity=${line.activity.centavos}¢"

    private fun obligationLine(line: ObligationLine): String =
        "name=${line.name}, amount=${line.amount.centavos}¢, dueDay=${line.dueDay}"

    private fun marketLine(line: MarketLine): String =
        "name=${line.name}, unit=${line.unit}, latest=${line.latest?.centavos ?: "null"}¢, " +
            "previous=${line.previous?.centavos ?: "null"}¢, stale=${line.stale}"

    private fun moneyText(money: Money): String {
        val pesos = money.centavos / CENTAVOS_PER_PESO
        val centavos = (money.centavos % CENTAVOS_PER_PESO).toString().padStart(2, '0')
        return "${money.centavos}¢ ($pesos.$centavos pesos)"
    }
}
