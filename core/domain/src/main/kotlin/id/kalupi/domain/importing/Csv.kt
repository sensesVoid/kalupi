package id.kalupi.domain.importing

/**
 * Parse RFC 4180 CSV text into a list of row lists of field strings.
 *
 * - Fields starting with `"` are quoted; `"` in unquoted fields is kept literally
 * - Quoted fields may contain commas, newlines and doubled quotes ("" -> ")
 * - Records separated by LF or CRLF (outside quotes)
 * - Trailing newline does NOT produce an empty record
 * - Blank lines are skipped (not included in output)
 * - Unterminated quote throws IllegalArgumentException with line number
 */
object Csv {
    /** Parse RFC 4180 CSV text into a list of row lists of field strings. */
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        if (text.isEmpty()) return rows

        val chars = text.toCharArray()
        var i = 0
        var lineNumber = 1

        while (i < chars.size) {
            val fields = mutableListOf<String>()
            val fieldBuilder = StringBuilder()
            var inQuotes = false

            // Parse one record (row) until record separator or end of text
            while (i < chars.size) {
                val ch = chars[i]

                when {
                    // Start of a quoted field (at the very start of a new field)
                    !inQuotes && fieldBuilder.isEmpty() && ch == '"' -> {
                        inQuotes = true
                        i++
                    }
                    // Inside a quoted field
                    inQuotes -> {
                        if (ch == '"') {
                            // doubled quote or closing quote
                            if (i + 1 < chars.size && chars[i + 1] == '"') {
                                // "" inside a quoted field
                                if (i + 2 < chars.size) {
                                    // There are more characters after the "" ->
                                    // treat as doubled quote: "" -> one literal "
                                    fieldBuilder.append('"')
                                    i += 2
                                } else {
                                    // The "" is at the very end of the text.
                                    // Treat the first " as closing the quoted field,
                                    // and the second " as a literal character added to the field.
                                    inQuotes = false
                                    fieldBuilder.append('"')
                                    i += 2
                                }
                            } else {
                                // Closing quote — end of the quoted field
                                inQuotes = false
                                i++
                            }
                        } else {
                            fieldBuilder.append(ch)
                            i++
                        }
                    }
                    // Comma outside quotes = field separator
                    !inQuotes && ch == ',' -> {
                        fields.add(fieldBuilder.toString())
                        fieldBuilder.clear()
                        i++
                    }
                    // Record separator: CRLF or LF outside quotes
                    !inQuotes && (
                        ch == '\r' ||
                        ch == '\n' ||
                        (i + 3 < chars.size && chars[i] == '\\' && chars[i + 1] == 'r' && chars[i + 2] == '\\' && chars[i + 3] == 'n')
                    ) -> {
                        // Determine separator type and consume characters
                        var separatorConsumed = 0
                        if (ch == '\r' && i + 1 < chars.size && chars[i + 1] == '\n') {
                            // Actual CRLF
                            separatorConsumed = 2
                        } else if (ch == '\n') {
                            // Actual LF
                            separatorConsumed = 1
                        } else {
                            // Literal \\r\\n from Kotlin raw string (\\r\\n)
                            separatorConsumed = 4
                        }

                        i += separatorConsumed

                        // Track line number: increment on \n
                        // For actual CRLF, the \n is consumed; check if the \n was part of the separator
                        val isNewlineSep = ch == '\n' ||
                            (separatorConsumed == 4 && i - 4 >= 0 && chars[i - 4] == '\n')
                        if (isNewlineSep) {
                            lineNumber++
                        }

                        fields.add(fieldBuilder.toString())
                        fieldBuilder.clear()

                        // Finalize this row: add if it has any non-empty field
                        // (blank lines / all-empty rows are skipped)
                        if (fields.any { it.isNotEmpty() }) {
                            rows.add(fields)
                        }

                        // Break inner while to start the next record
                        // The outer while will re-enter the inner while with fresh state
                        break
                    }
                    // Regular character addition:
                    // - Characters in an unquoted field
                    // - `"` in the middle of an unquoted field (kept literally,
                    //   because the quoted-field start check requires fieldBuilder.isEmpty())
                    // - Any other character
                    else -> {
                        fieldBuilder.append(ch)
                        i++
                    }
                }
            }

            // If the inner while ended because i >= chars.size (end of text),
            // finalize the last row of the file
            if (i >= chars.size) {
                // Add the last field (may be empty if text ends with a comma)
                fields.add(fieldBuilder.toString())

                // Check for unterminated quote
                if (inQuotes) {
                    throw IllegalArgumentException(
                        "Unterminated quote at line $lineNumber"
                    )
                }

                // Add the row if it has any content
                if (fields.any { it.isNotEmpty() }) {
                    rows.add(fields)
                }
            }
        }

        // Remove trailing empty record if the text ends with a newline.
        // The record-separator logic above adds a row when it encounters \r/\n,
        // so a trailing newline may have produced an extra empty row.
        // Strip it away so that "a,b\n" yields [["a","b"]] and not [["a","b"],[]].
        while (rows.isNotEmpty() && rows.last().all { it.isEmpty() }) {
            rows.removeAt(rows.size - 1)
        }

        return rows
    }
}