package id.kalupi.settings

import java.io.ByteArrayInputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class CsvFileTest {

    @Test
    fun `a small file is read as UTF-8 text`() {
        val text = "date,amount,payee\n2026-12-01,-100,Grab\n"
        val input = ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))
        assertEquals(text, readCsvText(input, maxBytes = 1024))
    }

    @Test
    fun `a file over the limit is rejected before it fills memory`() {
        val input = ByteArrayInputStream(ByteArray(2048) { 'a'.code.toByte() })
        assertThrows(CsvTooLargeException::class.java) {
            readCsvText(input, maxBytes = 1024)
        }
    }

    @Test
    fun `a file exactly at the limit is accepted`() {
        val input = ByteArrayInputStream(ByteArray(1024) { 'a'.code.toByte() })
        assertEquals(1024, readCsvText(input, maxBytes = 1024).length)
    }
}
