package id.kalupi.domain.importing

/**
 * RFC 4180 parser.
 *
 * - Fields split on commas; records end at LF or CRLF (outside quotes), so a
 *   trailing newline produces no empty record and a blank line is skipped.
 * - A quoted field (a `"` at the very start of a field) may contain commas,
 *   newlines and doubled quotes (`""` is one `"`).
 * - A quote inside an unquoted field is literal.
 * - An unterminated quote throws IllegalArgumentException with the line number.
 */
object Csv {

    // A parser is a state machine: the branches are the CSV grammar, and splitting the
    // loop to satisfy a complexity metric would scatter one piece of state.
    @Suppress("CyclomaticComplexMethod")
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var anyQuoted = false
        var line = 1
        var i = 0

        fun endRecord() {
            fields.add(field.toString())
            field.clear()
            // Blank lines are skipped, but a record of quoted empty fields ("" or "","") is real.
            if (fields.any { it.isNotEmpty() } || anyQuoted) {
                rows.add(fields.toList())
            }
            fields.clear()
            anyQuoted = false
        }

        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes && ch == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                    field.append('"')
                    i += 2
                }
                inQuotes && ch == '"' -> {
                    inQuotes = false
                    i++
                }
                !inQuotes && ch == '"' && field.isEmpty() -> {
                    inQuotes = true
                    anyQuoted = true
                    i++
                }
                inQuotes -> {
                    if (ch == '\n') line++
                    field.append(ch)
                    i++
                }
                ch == ',' -> {
                    fields.add(field.toString())
                    field.clear()
                    i++
                }
                ch == '\r' || ch == '\n' -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    i++
                    line++
                    endRecord()
                }
                else -> {
                    field.append(ch)
                    i++
                }
            }
        }
        require(!inQuotes) { "unterminated quote at line $line" }
        // Commit the last record unless the text ended on a separator.
        if (field.isNotEmpty() || fields.isNotEmpty() || anyQuoted) {
            endRecord()
        }
        return rows
    }
}
