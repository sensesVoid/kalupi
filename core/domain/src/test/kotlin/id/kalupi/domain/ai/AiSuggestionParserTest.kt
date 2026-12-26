package id.kalupi.domain.ai

import id.kalupi.model.Money
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

class AiSuggestionParserTest {

    @Test
    fun `valid JSON with ALL four actions parses correctly`() {
        val json = """{
            "suggestions": [
                {"title": "Reallocate", "rationale": "Balance shift", "action": "ASSIGN", "figure": 500, "categoryId": "env-1"},
                {"title": "Move funds", "rationale": "Transfer", "action": "MOVE", "figure": 300, "fromCategoryId": "env-1", "toCategoryId": "env-2"},
                {"title": "Cover shortfall", "rationale": "Insufficient", "action": "COVER", "figure": 0, "categoryId": "env-3", "fromCategoryId": "env-1"},
                {"title": "No action", "rationale": "Nothing needed", "action": "NONE", "figure": 0}
            ]
        }"""
        val result = AiSuggestionParser.parse(json, setOf("env-1", "env-2", "env-3"))
        assertTrue(result.isSuccess, "Valid JSON with all actions should parse")
        val suggestions = result.getOrNull()!!
        assertEquals(4, suggestions.size, "Should parse 4 suggestions")

        // Check ASSIGN
        val assign = suggestions[0]
        assertEquals("Reallocate", assign.title)
        assertEquals("Balance shift", assign.rationale)
        assertEquals(AiAction.Assign("env-1", Money.ofCentavos(500L)), assign.action)

        // Check MOVE
        val move = suggestions[1]
        assertEquals("Move funds", move.title)
        assertEquals("Transfer", move.rationale)
        assertEquals(AiAction.Move("env-1", "env-2", Money.ofCentavos(300L)), move.action)

        // Check COVER
        val cover = suggestions[2]
        assertEquals("Cover shortfall", cover.title)
        assertEquals("Insufficient", cover.rationale)
        assertEquals(AiAction.Cover("env-3", "env-1"), cover.action)

        // Check NONE
        val none = suggestions[3]
        assertEquals("No action", none.title)
        assertEquals("Nothing needed", none.rationale)
        assertTrue(none.action is AiAction.None)
    }

    @Test
    fun `rejects unknown category id for ASSIGN`() {
        val json = """
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "ASSIGN",
                "figure": 100, "categoryId": "unknown"}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "Unknown category id should fail")
    }

    @Test
    fun `rejects unknown category id for COVER`() {
        val json = """
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "COVER", "figure": 0,
                "categoryId": "unknown", "fromCategoryId": "env-1"}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "Unknown category id should fail")
    }

    @Test
    fun `rejects decimal amount`() {
        val json = """
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "ASSIGN", "figure": 248.5}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "Decimal amount should fail")
    }

    @Test
    fun `rejects string amount`() {
        val json = """
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "ASSIGN", "figure": "248"}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "String amount should fail")
    }

    @Test
    fun `rejects negative figure`() {
        val json = """
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "ASSIGN", "figure": -10}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "Negative figure should fail")
    }

    @Test
    fun `rejects malformed JSON`() {
        val result = AiSuggestionParser.parse("{invalid json", setOf("env-1"))
        assertTrue(!result.isSuccess, "Malformed JSON should fail with readable message")
    }

    @Test
    fun `rejects non-JSON reply`() {
        val result = AiSuggestionParser.parse("Here is some text analysis without json", setOf("env-1"))
        assertTrue(!result.isSuccess, "Non-JSON reply should fail with readable message")
    }

    @Test
    fun `rejects 6 suggestions`() {
        val json = """
            {"suggestions": [
                {"title": "S1", "rationale": "r1", "action": "NONE", "figure": 100},
                {"title": "S2", "rationale": "r2", "action": "NONE", "figure": 200},
                {"title": "S3", "rationale": "r3", "action": "NONE", "figure": 300},
                {"title": "S4", "rationale": "r4", "action": "NONE", "figure": 400},
                {"title": "S5", "rationale": "r5", "action": "NONE", "figure": 500},
                {"title": "S6", "rationale": "r6", "action": "NONE", "figure": 600}
            ]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "More than 5 suggestions should fail")
    }

    @Test
    fun `rejects MOVE with from == to`() {
        val json = """
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "MOVE", "figure": 100,
                "fromCategoryId": "env-1", "toCategoryId": "env-1"}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "MOVE with from == to should fail")
    }

    @Test
    fun `empty suggestions array succeeds with empty list`() {
        val json = """{"suggestions": []}"""
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(result.isSuccess, "Empty suggestions should succeed")
        assertEquals(0, result.getOrNull()?.size ?: 0, "Should return empty list")
    }

    @Test
    fun `valid suggestion with MOVE action and proper ids`() {
        val json = """
            {"suggestions": [{"title": "Move", "rationale": "transfer", "action": "MOVE",
                "figure": 250, "fromCategoryId": "env-1", "toCategoryId": "env-2"}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1", "env-2"))
        assertTrue(result.isSuccess)
        val s = result.getOrNull()!![0]
        assertEquals(AiAction.Move("env-1", "env-2", Money.ofCentavos(250L)), s.action)
    }

    @Test
    fun `valid suggestion with COVER action`() {
        val json = """
            {"suggestions": [{"title": "Cover", "rationale": "protect", "action": "COVER",
                "figure": 0, "categoryId": "env-1", "fromCategoryId": "env-2"}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1", "env-2"))
        assertTrue(result.isSuccess)
        val s = result.getOrNull()!![0]
        assertEquals(AiAction.Cover("env-1", "env-2"), s.action)
    }

    @Test
    fun `deeply nested JSON fails cleanly instead of overflowing the stack`() {
        val reply = "[".repeat(100_000) + "]".repeat(100_000)
        val result = AiSuggestionParser.parse(reply, emptySet())
        assertTrue(result.isFailure, "Deep nesting should fail, not throw an uncaught error")
    }
}
