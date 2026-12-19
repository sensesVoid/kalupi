package id.kalupi.domain.ai

import id.kalupi.model.Money
import id.kalupi.domain.ai.LlmMessage
import id.kalupi.domain.ai.LlmRole

/**
 * Builds the [LlmMessage] payload for the AI advisor.
 * 
 * Rules embedded in the system message:
 * - Propose only; never claim to have changed anything.
 * - Never invent figures or envelope ids.
 * - Use only the ids present in the context.
 * - Amounts are integer centavos.
 * - Answer with JSON only (a `suggestions` array).
 * - Maximum 5 suggestions.
 * - No investment advice.
 */
object AiPrompt {

    fun build(context: AiContext): List<LlmMessage> {
        val envelopesSummary = context.envelopes.joinToString("\n") {
            "id=${it.id}, name=${it.name}, available=${it.available.centavos}¢, assigned=${it.assigned.centavos}¢, activity=${it.activity.centavos}¢"
        }

        val obligationsSummary = context.obligations.joinToString("\n") {
            "name=${it.name}, amount=${it.amount.centavos}¢, dueDay=${it.dueDay}"
        }

        val marketSummary = context.market.joinToString("\n") {
            "name=${it.name}, unit=${it.unit}, latest=${it.latest?.centavos ?: "null"}¢, previous=${it.previous?.centavos ?: "null"}¢, stale=${it.stale}"
        }

        val systemMessage = """
            You are a financial advisor for Kalupi. Your task is to propose budget adjustments
            based on the provided context.

            **Strict Rules:**
            - Propose only. Never claim to have changed any budgets, envelopes, or records.
            - Never invent figures or envelope ids. Use only the ids present in the user context.
            - Amounts are integer centavos (1 peso = 100 centavos).
            - Answer with JSON only. Output must be a JSON object with a single key "suggestions"
              whose value is an array of suggestion objects. Maximum 5 suggestions.
            - Each suggestion must have: title, rationale, action, figure, and optionally
              categoryId, fromCategoryId, toCategoryId depending on the action.
            - No investment advice ever.
            - The deterministic financial engine is the source of truth; your suggestions are
              proposals for user confirmation.

            **Available actions:**
            - NONE: no change needed.
            - ASSIGN(categoryId, amount): assign amount centavos to the given category.
            - MOVE(fromCategoryId, toCategoryId, amount): move amount centavos from one category to another.
            - COVER(categoryId, fromCategoryId): cover a shortfall in categoryId from funds of fromCategoryId.

            **JSON Schema:**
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

        val userMessage = """
            AI Context for budget advisory:

            ENVELOPES (id, name, available centavos, assigned centavos, activity centavos):
            $envelopesSummary

            READY TO ASSIGN: ${context.readyToAssign.centavos}¢ (${PesoString(context.readyToAssign)})
            NET CASHABLE: ${context.netCashable.centavos}¢ (${PesoString(context.netCashable)})

            OBLIGATIONS (name, amount centavos, dueDay):
            $obligationsSummary

            MARKET LINES (name, unit, latest centavos, previous centavos, stale):
            $marketSummary

            Please propose adjustments as JSON suggestions only. No prose, no explanations outside JSON.
        """.trimIndent()

        return listOf(
            LlmMessage(role = LlmRole.SYSTEM, content = systemMessage),
            LlmMessage(role = LlmRole.USER, content = userMessage)
        )
    }

    private fun PesoString(money: Money): String {
        val pesos = money.centavos / 100L
        val centavos = money.centavos % 100L
        return if (centavos == 0L) "$pesos pesos" else "$pesos.$centavos pesos"
    }
}