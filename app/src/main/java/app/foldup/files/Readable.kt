package app.foldup.files

import java.io.File

/**
 * Text files (notes, lists, logs, settings…) and what another app asked
 * for when it asks Fold-Up for a file. Kit-nNote reads these: in Fold-Up,
 * touching one opens it there; asked from Kit-nNote, Fold-Up shows only
 * these. Without Android: tested on its own (ReadableTest).
 */
object Readable {
    /** Extension → its type, for the text files Android often doesn't name (.md, .log, .yaml…). */
    private val texts = mapOf(
        "txt" to "text/plain", "md" to "text/markdown", "markdown" to "text/markdown", "log" to "text/plain",
        "csv" to "text/csv", "tsv" to "text/tab-separated-values", "json" to "application/json", "xml" to "application/xml",
        "ini" to "text/plain", "conf" to "text/plain", "cfg" to "text/plain", "yaml" to "text/plain", "yml" to "text/plain",
        "toml" to "text/plain", "srt" to "text/plain", "properties" to "text/plain",
    )

    val EXTENSIONS: Set<String> get() = texts.keys

    /** Its type if it is a text file, else null. */
    fun textMime(f: File): String? = texts[Names.extension(f)]

    /** [mime] is one of the types [asked] (« text/* » for all texts; nothing asked or « */* »: all). */
    fun accepts(asked: List<String>, mime: String): Boolean =
        asked.isEmpty() || asked.any { a ->
            a == "*/*" || a == mime || (a.endsWith("/*") && mime.startsWith(a.dropLast(1)))
        }

    /** Only text was asked (Kit-nNote): Fold-Up then starts with the recent texts. */
    fun onlyText(asked: List<String>): Boolean =
        asked.isNotEmpty() && asked.all { it.startsWith("text/") || it == "application/json" || it == "application/xml" }
}
