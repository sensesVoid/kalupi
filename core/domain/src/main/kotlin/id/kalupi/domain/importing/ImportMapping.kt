package id.kalupi.domain.importing

import id.kalupi.model.Money
import java.time.LocalDate
import java.time.format.ResolverStyle
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder


object AmountFormat {
    /** Parse an amount string into a Money? value.

     * Accepts:
     *   - ₱1,234.56   (Philippine peso format with comma separator)
     *   - 1,234.56    (comma as thousand separator)
     *   - 1234.56    (no thousand separator)
     *   - -123.45    (negative)
     *   - +123.45    (positive)
     *   - (123.45)    — parentheses mean negative
     *   - (₱1,234.56) — parentheses with peso symbol mean negative
     *   - blank or unparseable → null (never throws)
     *
     * Delegates digit parsing to Money.parse under runCatching.
     */
    fun parse(text: String): Money? {
        if (text.isBlank()) return null

        val trimmed = text.trim()

        // Handle parentheses for negative: (123.45) or (₱1,234.56)
        val negative = trimmed.startsWith('(') && trimmed.endsWith(')')
        var numeric = trimmed

        if (negative) {
            // Strip surrounding parentheses
            numeric = numeric.drop(1).dropLast(1).trim()
        }

        if (numeric.isBlank()) return null

        // Remove ₱ symbol and spaces; keep commas and dots for now
        // We'll handle comma-as-thousand-separator after
        val cleaned = numeric.filter { it != '₱' && it != ' ' }

        if (cleaned.isBlank()) return null

        // If there are commas, they could be:
        // - Thousand separators: "1,234.56" -> remove commas -> "1234.56"
        // - Decimal separator in some locales, but we treat as thousand separator
        // Per the accepted formats, commas are thousand separators.
        // Remove all commas to get the plain number.
        val noCommas = cleaned.replace(",", "")

        if (noCommas.isBlank()) return null

        // Parse using Money.parse under runCatching so it never throws
        val money = try { Money.parse(noCommas) } catch (_: Exception) { return null }

        // Apply negative sign if needed (parentheses mean negative)
        return if (negative) -money else money
    }
}

enum class DateFormat {
    ISO,
    MONTH_FIRST,
    DAY_FIRST
}

object DateFormats {
    /** Parse a date string using the chosen format only.
     *
     * Formats:
     *   - ISO:      uuuu-MM-dd         (e.g., 2026-12-18)
     *   - MONTH_FIRST: MM/dd/uuuu       (e.g., 12/18/2026)
     *   - DAY_FIRST:  dd/MM/uuuu        (e.g., 18/12/2026)
     *
     * Strict parsing: ambiguous text is never guessed.
     *   - 13/02/2026 under MONTH_FIRST → null (13 is not a month)
     *   - 13/02/2026 under DAY_FIRST → 2026-02-13
     * Blank text returns null.
     *
     * Uses ResolverStyle.STRICT so that, e.g., 31/02/2026 is rejected.
     */
    fun parse(text: String, format: DateFormat): LocalDate? {
        if (text.isBlank()) return null

        val trimmed = text.trim()
        if (trimmed.isBlank()) return null

        return when (format) {
            DateFormat.ISO -> parseIso(trimmed)
            DateFormat.MONTH_FIRST -> parseMonthFirst(trimmed)
            DateFormat.DAY_FIRST -> parseDayFirst(trimmed)
        }
    }

    private fun parseIso(text: String): LocalDate? {
        // Strict ISO: uuuu-MM-dd
        val formatter = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)
        return tryParse(text, formatter)
    }

    private fun parseMonthFirst(text: String): LocalDate? {
        // MM/dd/uuuu - strict: month must be 1-12
        val formatter = DateTimeFormatter.ofPattern("MM/dd/uuuu").withResolverStyle(ResolverStyle.STRICT)
        return tryParse(text, formatter)
    }

    private fun parseDayFirst(text: String): LocalDate? {
        // dd/MM/uuuu - strict: day must be valid for the month
        val formatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
        return tryParse(text, formatter)
    }

    private fun tryParse(text: String, formatter: DateTimeFormatter): LocalDate? {
        try {
            return LocalDate.parse(text, formatter)
        } catch (_: Exception) {
            return null
        }
    }
}

enum class SignRule {
    AS_IS,
    NEGATE
}

data class ImportMapping(
    val dateColumn: Int,
    val amountColumn: Int,
    val descriptionColumn: Int?,
    val dateFormat: DateFormat = DateFormat.ISO,
    val signRule: SignRule = SignRule.AS_IS
)