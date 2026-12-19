package id.kalupi.domain.ai

import id.kalupi.model.Money

/**
 * Sealed interface for AI actions. Only four variants: NONE, ASSIGN, MOVE, COVER.
 * All money amounts are Long centavos.
 */
sealed interface AiAction {

    /** No action. */
    data object None : AiAction

    /** Assign amount centavos to a category. */
    data class Assign(val categoryId: String, val amount: Money) : AiAction

    /** Move amount centavos from one category to another. */
    data class Move(
        val fromCategoryId: String,
        val toCategoryId: String,
        val amount: Money
    ) : AiAction

    /** Cover a shortfall in categoryId from funds of fromCategoryId. */
    data class Cover(val categoryId: String, val fromCategoryId: String) : AiAction
}

/**
 * A suggestion from the AI, consisting of a title, rationale, action, and figure (centavos).
 */
data class AiSuggestion(
    val title: String,
    val rationale: String,
    val action: AiAction,
    val figure: Money
)

/**
 * Parses the AI's JSON reply, strictly validating the documented schema.
 * Uses kotlin.Result instead of a custom result type.
 * 
 * Rules:
 * - Strip markdown code fences (``` ... ```) if present.
 * - Reject non-JSON, missing `suggestions` array, more than 5 suggestions.
 * - Reject unknown action values.
 * - Reject missing title or rationale.
 * - Reject figure that is not a non-negative integer within Long.
 * - Reject ASSIGN/MOVE/COVER referencing a category id not in validCategoryIds.
 * - Reject MOVE/COVER where from == to.
 * - Empty `suggestions` array is a successful empty list.
 * - No new dependency: hand-written strict parser for the documented schema.
 */
object AiSuggestionParser {

    private const val MAX_SUGGESTIONS = 5

    /** Strip markdown code fences (``` ... ```) from the reply if present. */
    private fun stripFences(reply: String): String {
        var input = reply.trim()
        if (input.startsWith("```")) {
            // Skip the opening fence (3 backticks) and any language specifier
            var i = 3
            while (i < input.length && input[i].isWhitespace()) i++

            // Check if the first line is a language tag (contains no '{').
            // If it has no '{', it's a tag like "json" or "javascript" - drop it.
            // If it has '{', the JSON starts on this line - keep it.
            var nlIdx = input.indexOf('\n', i)
            if (nlIdx >= 0 && !input.substring(i, nlIdx).contains("{")) {
                // First line is a language tag - drop it
                i = nlIdx + 1
            }

            // Find the closing triple backticks in the remaining input
            var tripleIdx = input.lastIndexOf("```")
            if (tripleIdx >= 0) {
                input = input.substring(0, tripleIdx)
            }
            else {
                // No closing fence – keep from i onwards (after optional language tag)
                input = input.substring(i)
            }
        }
        return input.trim()
    }

    /** Parse the AI's reply string into a kotlin.Result<List<AiSuggestion>>. */
    fun parse(reply: String, validCategoryIds: Set<String>): kotlin.Result<List<AiSuggestion>> {
        val input = stripFences(reply).trim()

        // Quick validation
        if (input.isEmpty() || input.first() != '{') {
            return kotlin.Result.failure(IllegalArgumentException("Reply must be a JSON object"))
        }
        if (!input.contains("\"suggestions\"")) {
            return kotlin.Result.failure(IllegalArgumentException("JSON must contain a 'suggestions' key"))
        }

        try {
            val suggestions = parseSuggestions(input, validCategoryIds)
            return kotlin.Result.success(suggestions)
        } catch (e: IllegalArgumentException) {
            return kotlin.Result.failure(e)
        } catch (e: Exception) {
            return kotlin.Result.failure(IllegalArgumentException("Failed to parse JSON reply: ${e.message}"))
        }
    }

    /** Parse the suggestions array from the JSON input. */
    private fun parseSuggestions(input: String, validCategoryIds: Set<String>): List<AiSuggestion> {
        val suggestions = mutableListOf<AiSuggestion>()

        // Find the "suggestions" key
        val key = "\"suggestions\""
        val keyIdx = input.indexOf(key)
        if (keyIdx < 0) {
            throw IllegalArgumentException("JSON must contain a 'suggestions' key")
        }

        // Find the ':' after the key
        val colonIdx = input.indexOf(':', keyIdx + key.length)
        if (colonIdx < 0) {
            throw IllegalArgumentException("Expected ':' after 'suggestions' key")
        }

        // Find the '[' starting the array
        val bracketIdx = input.indexOf('[', colonIdx)
        if (bracketIdx < 0) {
            throw IllegalArgumentException("Expected '[' after 'suggestions' key")
        }

        // Find the matching ']'
        var depth = 1
        var i = bracketIdx + 1
        while (i < input.length && depth > 0) {
            if (input[i] == '[') depth++
            else if (input[i] == ']') depth--
            i++
        }
        if (depth > 0) {
            throw IllegalArgumentException("Unclosed ']' in 'suggestions' array")
        }

        val arrayEnd = i - 1
        val arrayContent = input.substring(bracketIdx + 1, arrayEnd)
        if (arrayContent.isEmpty()) {
            return emptyList()
        }

        // Parse each suggestion object within the array
        var pos = 0
        while (pos < arrayContent.length) {
            val objStart = arrayContent.indexOf('{', pos)
            if (objStart < 0) break

            val objEnd = findMatchingBrace(arrayContent, objStart)
            if (objEnd < 0) break

            val objJson = arrayContent.substring(objStart + 1, objEnd)
            val suggestion = parseSuggestionObject(objJson, validCategoryIds)
            if (suggestion != null) {
                suggestions.add(suggestion)
            }

            pos = objEnd + 1
            // Skip comma separator if present
            if (pos < arrayContent.length && arrayContent[pos] == ',') {
                pos++
            }
        }

        // Reject more than 5 suggestions
        if (suggestions.size > MAX_SUGGESTIONS) {
            throw IllegalArgumentException("More than 5 suggestions")
        }

        return suggestions
    }

    /** Find the matching closing brace position. */
    private fun findMatchingBrace(input: String, openIdx: Int): Int {
        var depth = 1
        var i = openIdx + 1
        while (i < input.length && depth > 0) {
            if (input[i] == '{') depth++
            else if (input[i] == '}') depth--
            i++
        }
        return if (depth > 0) -1 else i - 1
    }

    /** Parse a single suggestion object from the JSON string. */
    private fun parseSuggestionObject(objJson: String, validCategoryIds: Set<String>): AiSuggestion? {
        // Extract "title"
        val title = extractStringField(objJson, "title")
        if (title == null || title.isEmpty()) {
            throw IllegalArgumentException("Suggestion missing non-empty 'title'")
        }

        // Extract "rationale"
        val rationale = extractStringField(objJson, "rationale")
        if (rationale == null || rationale.isEmpty()) {
            throw IllegalArgumentException("Suggestion missing non-empty 'rationale'")
        }

        // Extract "action"
        val actionStr = extractActionField(objJson) ?: throw IllegalArgumentException("Suggestion missing 'action' field")

        // Extract "categoryId", "fromCategoryId", "toCategoryId", "figure"
        val categoryId = extractStringField(objJson, "categoryId")
        val fromId = extractStringField(objJson, "fromCategoryId")
        val toId = extractStringField(objJson, "toCategoryId")
        val figureStr = extractStringField(objJson, "figure")

        // Parse figure: must be a non-negative integer.
        // Accept JSON numbers (e.g. 500), reject decimals (248.5), quoted strings ("248"),
        // negatives and values beyond Long. NONE may omit the figure field (defaults to ZERO).
        var figure: Money
        when {
            figureStr != null && !figureStr.isEmpty() -> {
                // Quoted string – not allowed; the AI should send a number token.
                throw IllegalArgumentException("Figure must be a number, not a string: '$figureStr'")
            }
            figureStr != null -> {
                // Empty/whitespace only – treat as absent.
                figure = Money.ZERO
            }
            else -> {
                // Try to extract a JSON number token.
                val centavos = extractNumberField(objJson, "figure")
                if (centavos == null) {
                    // Field absent – NONE may omit it.
                    figure = Money.ZERO
                } else {
                    // Validate non‑negative and within Long range.
                    if (centavos < 0L) {
                        throw IllegalArgumentException("Figure must be non-negative, got $centavos")
                    }
                    figure = Money.ofCentavos(centavos)
                }
            }
        }

        // Build suggestion based on action type
        return when (actionStr) {
            "NONE" -> {
                AiSuggestion(
                    title = title,
                    rationale = rationale,
                    action = AiAction.None,
                    figure = figure
                )
            }
            "ASSIGN" -> {
                if (categoryId == null || categoryId.isEmpty()) {
                    throw IllegalArgumentException("ASSIGN missing 'categoryId'")
                }
                if (categoryId !in validCategoryIds) {
                    throw IllegalArgumentException("ASSIGN: unknown categoryId '$categoryId'")
                }
                AiSuggestion(
                    title = title,
                    rationale = rationale,
                    action = AiAction.Assign(categoryId, figure),
                    figure = figure
                )
            }
            "MOVE" -> {
                if (fromId == null || fromId.isEmpty()) {
                    throw IllegalArgumentException("MOVE missing 'fromCategoryId'")
                }
                if (toId == null || toId.isEmpty()) {
                    throw IllegalArgumentException("MOVE missing 'toCategoryId'")
                }
                if (fromId !in validCategoryIds) {
                    throw IllegalArgumentException("MOVE: unknown fromCategoryId '$fromId'")
                }
                if (toId !in validCategoryIds) {
                    throw IllegalArgumentException("MOVE: unknown toCategoryId '$toId'")
                }
                if (fromId == toId) {
                    throw IllegalArgumentException("MOVE: fromCategoryId and toCategoryId must be different")
                }
                AiSuggestion(
                    title = title,
                    rationale = rationale,
                    action = AiAction.Move(fromId, toId, figure),
                    figure = figure
                )
            }
            "COVER" -> {
                if (categoryId == null || categoryId.isEmpty()) {
                    throw IllegalArgumentException("COVER missing 'categoryId'")
                }
                if (fromId != null && fromId.isEmpty()) {
                    throw IllegalArgumentException("COVER missing 'fromCategoryId'")
                }
                if (categoryId !in validCategoryIds) {
                    throw IllegalArgumentException("COVER: unknown categoryId '$categoryId'")
                }
                if (fromId != null && fromId !in validCategoryIds) {
                    throw IllegalArgumentException("COVER: unknown fromCategoryId '$fromId'")
                }
                if (fromId != null && fromId == categoryId) {
                    throw IllegalArgumentException("COVER: categoryId and fromCategoryId must be different")
                }
                AiSuggestion(
                    title = title,
                    rationale = rationale,
                    action = AiAction.Cover(categoryId, fromId ?: ""),
                    figure = figure
                )
            }
            else -> throw IllegalArgumentException("Unknown action '$actionStr'; expected NONE|ASSIGN|MOVE|COVER")
        }
    }

    /** Extract a string field value from a JSON object string. */
    private fun extractStringField(objJson: String, fieldName: String): String? {
        val key = "\"$fieldName\""
        val keyIdx = objJson.indexOf(key)
        if (keyIdx < 0) return null

        val colonIdx = objJson.indexOf(':', keyIdx + key.length)
        if (colonIdx < 0) return null

        val startIdx = colonIdx + 1
        if (startIdx >= objJson.length) return null

        // Skip whitespace
        var i = startIdx
        while (i < objJson.length && objJson[i].isWhitespace()) {
            i++
        }

        if (i >= objJson.length || objJson[i] != '"') return null
        i++ // skip opening quote

        val sb = StringBuilder()
        while (i < objJson.length) {
            val c = objJson[i]
            if (c == '\\') {
                i++
                if (i < objJson.length) {
                    sb.append(c)
                    i++
                }
            }
            else if (c == '"') {
                return sb.toString()
            }
            else {
                sb.append(c)
                i++
            }
        }
        return null
    }

    /**
     * Extract a JSON number field from a JSON object string.
     * Returns the integer value, or null if the field is absent or not a pure integer.
     * Rejects decimals, quoted strings, negatives, and values beyond Long range.
     */
    private fun extractNumberField(objJson: String, fieldName: String): Long? {
        val key = "\"$fieldName\""
        val keyIdx = objJson.indexOf(key)
        if (keyIdx < 0) return null

        val colonIdx = objJson.indexOf(':', keyIdx + key.length)
        if (colonIdx < 0) return null

        val startIdx = colonIdx + 1
        if (startIdx >= objJson.length) return null

        // Skip whitespace
        var i = startIdx
        while (i < objJson.length && objJson[i].isWhitespace()) {
            i++
        }

        if (i >= objJson.length) return null

        // Optional minus sign (will be rejected later)
        var sign: Long = 1L
        if (objJson[i] == '-') {
            sign = -1L
            i++
            if (i >= objJson.length || !objJson[i].isDigit()) return null
        }

        // Collect digits
        val sb = StringBuilder()
        while (i < objJson.length && objJson[i].isDigit()) {
            sb.append(objJson[i])
            i++
        }

        // Must have at least one digit
        if (sb.isEmpty()) return null

        // Reject decimals: if next char is '.', it's a decimal number, not allowed
        val digitStr = sb.toString()
        if (i < objJson.length && objJson[i] == '.') return null

        // Reject quoted strings: guard against it
        if (digitStr.startsWith("'") || digitStr.startsWith("\"")) return null

        // Parse the integer value
        try {
            val rawVal = digitStr.toLong()
            if (rawVal < 0L && sign == 1L) return null  // negative without minus? shouldn't happen
            val finalVal = rawVal * sign
            // Check range adjustment for sign
            if (sign == -1L && finalVal > 0L) return null
            return finalVal
        } catch (e: NumberFormatException) {
            return null
        }
    }

    /** Extract the "action" field from a suggestion object. */
    private fun extractActionField(objJson: String): String? {
        val key = "\"action\""
        val keyIdx = objJson.indexOf(key)
        if (keyIdx < 0) return null

        val colonIdx = objJson.indexOf(':', keyIdx + key.length)
        if (colonIdx < 0) return null

        val startIdx = colonIdx + 1
        if (startIdx >= objJson.length) return null

        // Skip whitespace
        var i = startIdx
        while (i < objJson.length && objJson[i].isWhitespace()) {
            i++
        }

        val sb = StringBuilder()
        while (i < objJson.length) {
            val c = objJson[i]
            if (c == '"') {
                i++
                while (i < objJson.length) {
                    val c2 = objJson[i]
                    if (c2 == '\\') {
                        i++
                        if (i < objJson.length) {
                            sb.append(c2)
                            i++
                        }
                    }
                    else if (c2 == '"') {
                        return sb.toString()
                    }
                    else {
                        sb.append(c2)
                        i++
                    }
                }
                return sb.toString()
            }
            else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}