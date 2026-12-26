package id.kalupi.settings

import java.io.ByteArrayOutputStream
import java.io.InputStream

internal const val MAX_CSV_FILE_BYTES = 16 * 1024 * 1024
private const val READ_CHUNK_BYTES = 64 * 1024

/** A picked CSV file is larger than the import limit. */
internal class CsvTooLargeException : Exception("The file is larger than the 16 MB import limit")

/**
 * Reads a picked CSV file as UTF-8 text, refusing anything over [maxBytes] while reading so
 * a large or hostile file cannot exhaust the heap before the parser sees it.
 */
internal fun readCsvText(input: InputStream, maxBytes: Int = MAX_CSV_FILE_BYTES): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(READ_CHUNK_BYTES)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (out.size() + read > maxBytes) throw CsvTooLargeException()
        out.write(buffer, 0, read)
    }
    return out.toByteArray().toString(Charsets.UTF_8)
}
