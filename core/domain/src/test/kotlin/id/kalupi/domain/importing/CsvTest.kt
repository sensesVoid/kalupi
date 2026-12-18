package id.kalupi.domain.importing

import id.kalupi.domain.importing.Csv
import id.kalupi.domain.importing.AmountFormat
import id.kalupi.domain.importing.DateFormats
import id.kalupi.domain.importing.DateFormat
import id.kalupi.domain.importing.SignRule
import id.kalupi.domain.importing.ImportMapping
import id.kalupi.model.Money
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.LocalDate

class CsvTest {

    @Test fun `quoted field with comma parses correctly`() {
        val text = """a,"b,c",d"""
        val result = Csv.parse(text)
        assertEquals(1, result.size)
        assertEquals(listOf("a", "b,c", "d"), result[0])
    }

    @Test fun `escaped quotes in quoted field`() {
        val text = "\"say \"\"hi\"\"\""
        val result = Csv.parse(text)
        // The field value should be say "hi" (the inner "" becomes ")
        assertEquals(1, result.size)
        assertEquals(listOf("say \"hi\""), result[0])
    }

    @Test fun `embedded newline inside quotes is one field`() {
        val text = """a,"b
c",d"""
        val result = Csv.parse(text)
        // The embedded newline is part of the quoted field
        assertEquals(1, result.size)
        assertEquals(listOf("a", "b\nc", "d"), result[0])
    }

    @Test fun `CRLF and trailing newline`() {
        val text = "a,b\r\nc,d\r\n"
        val result = Csv.parse(text)
        assertEquals(2, result.size)
        assertEquals(listOf("a", "b"), result[0])
        assertEquals(listOf("c", "d"), result[1])
    }

    @Test fun `unterminated quote throws`() {
        val text = """a,"b,c,d"""
        assertThrows(IllegalArgumentException::class.java) {
            Csv.parse(text)
        }
    }

    @Test fun `blank lines are skipped`() {
        val text = """a,b,c

d,e,f"""
        val result = Csv.parse(text)
        // The blank line is skipped; the row after it survives.
        assertEquals(2, result.size)
        assertEquals(listOf("a", "b", "c"), result[0])
        assertEquals(listOf("d", "e", "f"), result[1])
    }

    @Test fun `blank lines at end are not produced as empty records`() {
        val text = "a,b,c\n"
        val result = Csv.parse(text)
        assertEquals(1, result.size)
        assertEquals(listOf("a", "b", "c"), result[0])
    }

    @Test fun `a quoted empty field is a real record`() {
        assertEquals(listOf(listOf("")), Csv.parse("\"\""))
    }

    @Test fun `amountFormat_phiPesos`() {
        assertEquals(123456, AmountFormat.parse("₱1,234.56")?.centavos)
    }

    @Test fun `amountFormat_noPesoSymbol`() {
        assertEquals(123456, AmountFormat.parse("1,234.56")?.centavos)
    }

    @Test fun `amountFormat_noThousandSep`() {
        assertEquals(123456, AmountFormat.parse("1234.56")?.centavos)
    }

    @Test fun `amountFormat_parenthesesNegative`() {
        assertEquals(-12345, AmountFormat.parse("(123.45)")?.centavos)
    }

    @Test fun `amountFormat_wPesoParenthesesNegative`() {
        assertEquals(-123456, AmountFormat.parse("(₱1,234.56)")?.centavos)
    }

    @Test fun `amountFormat_parenthesesNeverFlipAnInnerMinus`() {
        assertEquals(-12345, AmountFormat.parse("(-123.45)")?.centavos)
    }

    @Test fun `amountFormat_negative`() {
        assertEquals(-12345, AmountFormat.parse("-123.45")?.centavos)
    }

    @Test fun `amountFormat_positive`() {
        assertEquals(12345, AmountFormat.parse("+123.45")?.centavos)
    }

    @Test fun `amountFormat_blankReturnsNull`() {
        assertNull(AmountFormat.parse(""))
        assertNull(AmountFormat.parse("   "))
    }

    @Test fun `amountFormat_unparseableReturnsNull`() {
        assertNull(AmountFormat.parse("abc"))
        assertNull(AmountFormat.parse("1.234"))
    }

    @Test fun `dateFormats_ISO`() {
        assertEquals(LocalDate.of(2026, 12, 18), DateFormats.parse("2026-12-18", DateFormat.ISO))
    }

    @Test fun `dateFormats_MONTH_FIRST`() {
        assertEquals(LocalDate.of(2026, 12, 18), DateFormats.parse("12/18/2026", DateFormat.MONTH_FIRST))
    }

    @Test fun `dateFormats_DAY_FIRST`() {
        assertEquals(LocalDate.of(2026, 12, 18), DateFormats.parse("18/12/2026", DateFormat.DAY_FIRST))
    }

    @Test fun `dateFormats_ambiguous_MONTH_FIRST_returns_null`() {
        assertNull(DateFormats.parse("13/02/2026", DateFormat.MONTH_FIRST))
    }

    @Test fun `dateFormats_ambiguous_DAY_FIRST_returns_date`() {
        assertEquals(LocalDate.of(2026, 2, 13), DateFormats.parse("13/02/2026", DateFormat.DAY_FIRST))
    }

    @Test fun `dateFormats_blankReturnsNull`() {
        assertNull(DateFormats.parse("", DateFormat.ISO))
        assertNull(DateFormats.parse("  ", DateFormat.ISO))
    }

    @Test fun `importMapping_creation`() {
        val mapping = ImportMapping(dateColumn = 0, amountColumn = 1, descriptionColumn = 2)
        assertEquals(0, mapping.dateColumn)
        assertEquals(1, mapping.amountColumn)
        assertEquals(2, mapping.descriptionColumn!!)
        assertEquals(DateFormat.ISO, mapping.dateFormat)
        assertEquals(SignRule.AS_IS, mapping.signRule)
    }

    @Test fun `importMapping_withCustomFormatAndSign`() {
        val mapping = ImportMapping(
            dateColumn = 1,
            amountColumn = 3,
            descriptionColumn = 0,
            dateFormat = DateFormat.MONTH_FIRST,
            signRule = SignRule.NEGATE
        )
        assertEquals(1, mapping.dateColumn)
        assertEquals(3, mapping.amountColumn)
        assertEquals(0, mapping.descriptionColumn!!)
        assertEquals(DateFormat.MONTH_FIRST, mapping.dateFormat)
        assertEquals(SignRule.NEGATE, mapping.signRule)
    }
}
