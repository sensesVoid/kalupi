package id.kalupi.domain.ai

import id.kalupi.model.Money
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

class AiPromptTest {

    @Test
    fun `prompt contains figures and envelope names from context`() {
        val money1000 = Money.ofCentavos(1000L)
        val money500 = Money.ofCentavos(500L)
        val money200 = Money.ofCentavos(200L)
        val money800 = Money.ofCentavos(800L)
        val money300 = Money.ofCentavos(300L)

        val context = AiContext(
            envelopes = listOf(
                EnvelopeLine(
                    id = "env-1", name = "Food", available = money1000,
                    assigned = Money.ZERO, activity = Money.ZERO,
                ),
                EnvelopeLine(
                    id = "env-2", name = "Utilities", available = money500,
                    assigned = Money.ZERO, activity = Money.ZERO,
                ),
            ),
            readyToAssign = money200,
            netCashable = money300,
            obligations = listOf(
                ObligationLine(name = "Rent", amount = money800, dueDay = 1),
                ObligationLine(name = "Internet", amount = money300, dueDay = 15),
            ),
            market = listOf(
                MarketLine(
                    name = "Rice", unit = "kg", latest = Money.ofCentavos(100),
                    previous = Money.ofCentavos(120), stale = false,
                ),
                MarketLine(
                    name = "Eggs", unit = "dozen", latest = Money.ofCentavos(25),
                    previous = Money.ofCentavos(30), stale = true,
                ),
            ),
        )

        val messages = AiPrompt.build(context)

        // Verify system message contains the propose-only rule
        val systemMsg = messages.find { it.role == LlmRole.SYSTEM }?.content ?: ""
        assertTrue(systemMsg.lowercase().contains("propose only"), "System message must state propose-only rule")
        assertTrue(systemMsg.lowercase().contains("never invent"), "System message must state never invent figures")
        assertTrue(systemMsg.lowercase().contains("json only"), "System message must state answer in JSON")

        // Verify user message contains all figures and envelope info
        val userMsg = messages.find { it.role == LlmRole.USER }?.content ?: ""
        assertTrue(userMsg.contains("1000"), "User message must contain envelope available amount 1000")
        assertTrue(userMsg.contains("500"), "User message must contain envelope available amount 500")
        assertTrue(userMsg.contains("200"), "User message must contain readyToAssign amount 200")
        assertTrue(userMsg.contains("800"), "User message must contain obligation amount 800")
        assertTrue(userMsg.contains("300"), "User message must contain netCashable amount 300")
        assertTrue(userMsg.contains("Food"), "User message must contain envelope name Food")
        assertTrue(userMsg.contains("Utilities"), "User message must contain envelope name Utilities")
        assertTrue(userMsg.contains("Rent"), "User message must contain obligation name Rent")
        assertTrue(userMsg.contains("Internet"), "User message must contain obligation name Internet")
        assertTrue(userMsg.contains("Rice"), "User message must contain market name Rice")
        assertTrue(userMsg.contains("Eggs"), "User message must contain market name Eggs")
    }

    @Test
    fun `valid JSON reply parses into expected suggestions`() {
        val json = """
            {"suggestions": [
                {"title": "Reallocate funds", "rationale": "Move from Food to Utilities",
                 "action": "MOVE", "figure": 500, "fromCategoryId": "env-1", "toCategoryId": "env-2"},
                {"title": "Cover rent", "rationale": "Insufficient funds", "action": "COVER",
                 "figure": 0, "categoryId": "env-2", "fromCategoryId": null, "toCategoryId": null}
            ]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1", "env-2"))
        assertTrue(result.isSuccess, "Parsing valid JSON should succeed")
        assertEquals(2, result.getOrNull()?.size ?: 0, "Should parse 2 suggestions")
    }

    @Test
    fun `fenced reply parses`() {
        val json = "```json\n" +
            "{\"suggestions\": [{\"title\": \"Test\", \"rationale\": \"test\", " +
            "\"action\": \"NONE\", \"figure\": 100}]}```"
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(result.isSuccess, "Fenced JSON should parse after stripping fence")
    }

    @Test
    fun `rejects unknown category id`() {
        val json = """
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "ASSIGN",
                "figure": 100, "categoryId": "nonexistent"}]}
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
        val result = AiSuggestionParser.parse("not json at all", setOf("env-1"))
        assertTrue(!result.isSuccess, "Malformed JSON should fail with readable message")
    }

    @Test
    fun `rejects non-JSON reply`() {
        val result = AiSuggestionParser.parse(
            "Here is my analysis:\n- suggestion 1...\n- suggestion 2...",
            setOf("env-1"),
        )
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
            {"suggestions": [{"title": "Test", "rationale": "test", "action": "MOVE",
                "figure": 100, "fromCategoryId": "env-1", "toCategoryId": "env-1"}]}
        """.trimIndent()
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(!result.isSuccess, "MOVE with from == to should fail")
    }

    @Test
    fun `empty suggestions array is success with empty list`() {
        val json = """{"suggestions": []}"""
        val result = AiSuggestionParser.parse(json, setOf("env-1"))
        assertTrue(result.isSuccess, "Empty suggestions should succeed")
        assertEquals(0, result.getOrNull()?.size ?: 0, "Should return empty list")
    }
}
