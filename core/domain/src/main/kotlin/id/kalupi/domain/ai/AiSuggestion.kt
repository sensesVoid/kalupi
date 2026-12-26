package id.kalupi.domain.ai

import id.kalupi.model.Money

/** The four actions the advisor may propose. Amounts are Long centavos. */
sealed interface AiAction {

    /** Nothing to change. */
    data object None : AiAction

    /** Assign [amount] centavos to [categoryId]. */
    data class Assign(val categoryId: String, val amount: Money) : AiAction

    /** Move [amount] centavos from [fromCategoryId] to [toCategoryId]. */
    data class Move(
        val fromCategoryId: String,
        val toCategoryId: String,
        val amount: Money,
    ) : AiAction

    /** Cover a shortfall in [categoryId] from [fromCategoryId]. */
    data class Cover(val categoryId: String, val fromCategoryId: String) : AiAction
}

/** One validated proposal from the AI. The user still has to confirm it. */
data class AiSuggestion(
    val title: String,
    val rationale: String,
    val action: AiAction,
    val figure: Money,
)

/**
 * Strictly parses the documented JSON reply into validated suggestions.
 * Any deviation fails the whole reply with a readable message - the parser never guesses.
 */
object AiSuggestionParser {

    private const val MAX_SUGGESTIONS = 5
    private const val FENCE = "```"

    fun parse(reply: String, validCategoryIds: Set<String>): Result<List<AiSuggestion>> =
        runCatching { parseDocument(stripFences(reply), validCategoryIds) }

    /** Drops a markdown code fence (with or without a language tag) when present. */
    private fun stripFences(reply: String): String {
        val text = reply.trim()
        if (!text.startsWith(FENCE)) return text
        val inner = text.removePrefix(FENCE)
        val content = if (inner.substringBefore('\n').contains('{')) inner else inner.substringAfter('\n', "")
        val closing = content.lastIndexOf(FENCE)
        return (if (closing >= 0) content.substring(0, closing) else content).trim()
    }

    private fun parseDocument(text: String, validCategoryIds: Set<String>): List<AiSuggestion> {
        val root = JsonReader(text).parseDocument() as? JsonValue.Obj
            ?: fail("the reply must be a JSON object")
        val suggestions = root.fields["suggestions"] as? JsonValue.Arr
            ?: fail("the reply must have a 'suggestions' array")
        require(suggestions.items.size <= MAX_SUGGESTIONS) {
            "at most $MAX_SUGGESTIONS suggestions are allowed, got ${suggestions.items.size}"
        }
        return suggestions.items.map { toSuggestion(it, validCategoryIds) }
    }

    private fun toSuggestion(value: JsonValue, validCategoryIds: Set<String>): AiSuggestion {
        val obj = value as? JsonValue.Obj ?: fail("each suggestion must be a JSON object")
        val title = requiredText(obj, "title")
        val rationale = requiredText(obj, "rationale")
        val actionName = requiredText(obj, "action")
        val figure = figureOf(obj, required = actionName != "NONE")
        return AiSuggestion(title, rationale, toAction(actionName, obj, validCategoryIds, figure), figure)
    }

    private fun toAction(
        name: String,
        obj: JsonValue.Obj,
        validCategoryIds: Set<String>,
        figure: Money,
    ): AiAction = when (name) {
        "NONE" -> AiAction.None
        "ASSIGN" -> AiAction.Assign(category(obj, "categoryId", validCategoryIds, required = true), figure)
        "MOVE" -> moveAction(obj, validCategoryIds, figure)
        "COVER" -> coverAction(obj, validCategoryIds)
        else -> fail("unknown action '$name'; expected NONE, ASSIGN, MOVE or COVER")
    }

    private fun moveAction(obj: JsonValue.Obj, validCategoryIds: Set<String>, figure: Money): AiAction {
        val from = category(obj, "fromCategoryId", validCategoryIds, required = true)
        val to = category(obj, "toCategoryId", validCategoryIds, required = true)
        require(from != to) { "MOVE needs different from and to categories" }
        return AiAction.Move(from, to, figure)
    }

    private fun coverAction(obj: JsonValue.Obj, validCategoryIds: Set<String>): AiAction {
        val target = category(obj, "categoryId", validCategoryIds, required = true)
        val from = category(obj, "fromCategoryId", validCategoryIds, required = false)
        require(from.isEmpty() || from != target) { "COVER needs different category and source" }
        return AiAction.Cover(target, from)
    }

    private fun requiredText(obj: JsonValue.Obj, field: String): String {
        val text = (obj.fields[field] as? JsonValue.Str)?.value
        require(!text.isNullOrBlank()) { "a suggestion is missing '$field'" }
        return text
    }

    private fun figureOf(obj: JsonValue.Obj, required: Boolean): Money {
        val token = (obj.fields["figure"] as? JsonValue.Num)?.token
        if (token == null) {
            require(!required) { "a figure is required for this action" }
            return Money.ZERO
        }
        require(token.all { it.isDigit() }) {
            "figure must be a non-negative integer in centavos, got '$token'"
        }
        return Money.ofCentavos(token.toLongOrNull() ?: fail("figure is out of range: '$token'"))
    }

    /** Empty means absent; only an optional field may be absent. */
    private fun category(obj: JsonValue.Obj, field: String, ids: Set<String>, required: Boolean): String {
        val id = (obj.fields[field] as? JsonValue.Str)?.value
        if (id.isNullOrBlank()) {
            require(!required) { "missing '$field'" }
            return ""
        }
        require(id in ids) { "'$field' references unknown category '$id'" }
        return id
    }
}

private fun <T> fail(message: String): T = error(message)

/** The minimal JSON value set the reply schema needs. */
private sealed interface JsonValue {
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val token: String) : JsonValue
    data object Null : JsonValue
}

/** A strict recursive-descent reader: every malformed input fails with a position. */
private class JsonReader(private val text: String) {

    private var pos = 0
    private var depth = 0

    fun parseDocument(): JsonValue {
        val value = parseValue()
        skipWhitespace()
        require(pos == text.length) { "unexpected trailing characters at $pos" }
        return value
    }

    private fun parseValue(): JsonValue {
        skipWhitespace()
        require(pos < text.length) { "unexpected end of input" }
        // A hostile or broken reply must not recurse without bound and crash with a StackOverflowError.
        require(depth < MAX_DEPTH) { "JSON is nested too deeply" }
        depth++
        try {
            return when (val c = text[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonValue.Str(parseString())
                't' -> parseLiteral("true")
                'f' -> parseLiteral("false")
                'n' -> parseLiteral("null")
                else -> {
                    require(c == '-' || c.isDigit()) { "unexpected character '$c' at $pos" }
                    val start = pos
                    if (c == '-') pos++
                    while (pos < text.length && (text[pos].isDigit() || text[pos] in ".eE+-")) pos++
                    JsonValue.Num(text.substring(start, pos))
                }
            }
        } finally {
            depth--
        }
    }

    private fun parseLiteral(literal: String): JsonValue {
        require(text.startsWith(literal, pos)) { "invalid literal at $pos" }
        pos += literal.length
        return if (literal == "null") JsonValue.Null else JsonValue.Str(literal)
    }

    private fun parseObject(): JsonValue.Obj {
        expect('{')
        val fields = mutableMapOf<String, JsonValue>()
        skipWhitespace()
        if (peek() == '}') {
            pos++
            return JsonValue.Obj(fields)
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            expect(':')
            fields[key] = parseValue()
            skipWhitespace()
            if (peek() == ',') {
                pos++
            } else {
                expect('}')
                return JsonValue.Obj(fields)
            }
        }
    }

    private fun parseArray(): JsonValue.Arr {
        expect('[')
        val items = mutableListOf<JsonValue>()
        skipWhitespace()
        if (peek() == ']') {
            pos++
            return JsonValue.Arr(items)
        }
        while (true) {
            items.add(parseValue())
            skipWhitespace()
            if (peek() == ',') {
                pos++
            } else {
                expect(']')
                return JsonValue.Arr(items)
            }
        }
    }

    private fun parseString(): String {
        expect('"')
        val value = StringBuilder()
        while (true) {
            require(pos < text.length) { "unterminated string" }
            when (val c = text[pos++]) {
                '"' -> return value.toString()
                '\\' -> value.append(parseEscape())
                else -> value.append(c)
            }
        }
    }

    private fun parseEscape(): Char {
        require(pos < text.length) { "unterminated escape" }
        val c = text[pos++]
        if (c != 'u') return ESCAPES[c] ?: fail("invalid escape '\\$c'")
        require(pos + UNICODE_ESCAPE_LENGTH <= text.length) { "invalid unicode escape" }
        val hex = text.substring(pos, pos + UNICODE_ESCAPE_LENGTH)
        pos += UNICODE_ESCAPE_LENGTH
        return hex.toIntOrNull(HEX_RADIX)?.toChar() ?: fail("invalid unicode escape '$hex'")
    }

    private fun skipWhitespace() {
        while (pos < text.length && text[pos].isWhitespace()) pos++
    }

    private fun peek(): Char {
        require(pos < text.length) { "unexpected end of input" }
        return text[pos]
    }

    private fun expect(c: Char) {
        skipWhitespace()
        require(peek() == c) { "expected '$c' at $pos" }
        pos++
    }

    private companion object {
        const val MAX_DEPTH = 32
        const val UNICODE_ESCAPE_LENGTH = 4
        const val HEX_RADIX = 16
        val ESCAPES = mapOf(
            '"' to '"',
            '\\' to '\\',
            '/' to '/',
            'b' to '\b',
            'f' to '\u000C',
            'n' to '\n',
            'r' to '\r',
            't' to '\t',
        )
    }
}
