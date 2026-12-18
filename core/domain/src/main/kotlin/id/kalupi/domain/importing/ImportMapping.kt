package id.kalupi.domain.importing

import id.kalupi.model.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

object AmountFormat {
    // Accepts ₱1,234.56, 1,234.56, 1234.56, -123.45, +123.45, and (…) for negative.
    // Blank or unparseable text is null, never an exception.
    fun parse(text: String): Money? {
        val trimmed = text.trim()
        val negative = trimmed.startsWith('(') && trimmed.endsWith(')')
        val inner = if (negative) trimmed.drop(1).dropLast(1) else trimmed
        val cleaned = inner.filter { it != '₱' && it != ' ' }.replace(",", "")
        return runCatching { Money.parse(cleaned) }
            .getOrNull()
            // Parentheses are the negative marker, so they never flip an inner minus to positive.
            ?.let { money -> if (negative) { if (money.isNegative()) money else -money } else money }
    }
}

enum class DateFormat {
    ISO,
    MONTH_FIRST,
    DAY_FIRST
}

object DateFormats {
    private val formats: Map<DateFormat, DateTimeFormatter> = mapOf(
        DateFormat.ISO to DateTimeFormatter.ofPattern("uuuu-MM-dd"),
        DateFormat.MONTH_FIRST to DateTimeFormatter.ofPattern("MM/dd/uuuu"),
        DateFormat.DAY_FIRST to DateTimeFormatter.ofPattern("dd/MM/uuuu"),
    ).mapValues { (_, formatter) -> formatter.withResolverStyle(ResolverStyle.STRICT) }

    // Strict parsing with the chosen format only: an ambiguous text is never guessed
    // (13/02/2026 under MONTH_FIRST is null because 13 is not a month).
    fun parse(text: String, format: DateFormat): LocalDate? =
        runCatching { LocalDate.parse(text.trim(), formats.getValue(format)) }.getOrNull()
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
    val signRule: SignRule = SignRule.AS_IS,
)
