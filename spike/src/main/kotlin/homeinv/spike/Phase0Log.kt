package homeinv.spike

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One CSV row per photographed item, in the phone's app storage
 * (Android/data/app.homeinv.spike/files/phase0/phase0.csv). Shared out of the
 * app with the Share button; the photos sit next to it.
 */
class Phase0Log(val dir: File) {

    val csv = File(dir, "phase0.csv")

    init {
        dir.mkdirs()
        if (!csv.exists()) csv.writeText(COLUMNS.joinToString(",") + "\n")
    }

    fun append(entry: Entry) {
        val row = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()),
            entry.photo,
            entry.truth,
            entry.mlkitCategory,
            (entry.mlkitCategory == entry.truth).toString(),
            entry.mlkitLabels,
            entry.mlkitMs.toString(),
            entry.cloudCategory.orEmpty(),
            entry.cloudCategory?.let { (it == entry.truth).toString() }.orEmpty(),
            entry.cloudConfidence.orEmpty(),
            entry.cloudBrand.orEmpty(),
            entry.cloudModelNumber.orEmpty(),
            entry.cloudSerial.orEmpty(),
            entry.cloudMs?.toString().orEmpty(),
            entry.cloudInputTokens?.toString().orEmpty(),
            entry.cloudOutputTokens?.toString().orEmpty(),
            entry.cloudError.orEmpty(),
            entry.trueSerial,
            serialHit(entry.trueSerial, entry.ocrText),
            serialHit(entry.trueSerial, entry.cloudSerial.orEmpty()),
            entry.ocrText,
        )
        csv.appendText(row.joinToString(",") { escape(it) } + "\n")
    }

    fun tally(): Tally {
        val rows = csv.readLines().drop(1).filter { it.isNotBlank() }.map { parseLine(it) }
        fun col(row: List<String>, name: String) = row.getOrElse(COLUMNS.indexOf(name)) { "" }
        val withSerial = rows.filter { col(it, "true_serial").isNotBlank() }
        val cloudRows = rows.filter { col(it, "cloud_correct").isNotBlank() }
        return Tally(
            items = rows.size,
            mlkitRight = rows.count { col(it, "mlkit_correct") == "true" },
            cloudTried = cloudRows.size,
            cloudRight = cloudRows.count { col(it, "cloud_correct") == "true" },
            eitherRight = rows.count { col(it, "mlkit_correct") == "true" || col(it, "cloud_correct") == "true" },
            serialPhotos = withSerial.size,
            ocrSerialHits = withSerial.count { col(it, "ocr_serial_hit") == "true" },
            cloudSerialHits = withSerial.count { col(it, "cloud_serial_hit") == "true" },
            cloudInputTokens = cloudRows.sumOf { col(it, "cloud_input_tokens").toLongOrNull() ?: 0L },
            cloudOutputTokens = cloudRows.sumOf { col(it, "cloud_output_tokens").toLongOrNull() ?: 0L },
        )
    }

    data class Entry(
        val photo: String,
        val truth: String,
        val mlkitCategory: String,
        val mlkitLabels: String,
        val mlkitMs: Long,
        val ocrText: String,
        val cloudCategory: String?,
        val cloudConfidence: String?,
        val cloudBrand: String?,
        val cloudModelNumber: String?,
        val cloudSerial: String?,
        val cloudMs: Long?,
        val cloudInputTokens: Int?,
        val cloudOutputTokens: Int?,
        val cloudError: String?,
        val trueSerial: String,
    )

    data class Tally(
        val items: Int,
        val mlkitRight: Int,
        val cloudTried: Int,
        val cloudRight: Int,
        val eitherRight: Int,
        val serialPhotos: Int,
        val ocrSerialHits: Int,
        val cloudSerialHits: Int,
        val cloudInputTokens: Long,
        val cloudOutputTokens: Long,
    )

    companion object {
        val COLUMNS = listOf(
            "timestamp", "photo", "truth",
            "mlkit_category", "mlkit_correct", "mlkit_labels", "mlkit_ms",
            "cloud_category", "cloud_correct", "cloud_confidence", "cloud_brand",
            "cloud_model_number", "cloud_serial", "cloud_ms",
            "cloud_input_tokens", "cloud_output_tokens", "cloud_error",
            "true_serial", "ocr_serial_hit", "cloud_serial_hit", "ocr_text",
        )

        /** Serial plates are compared ignoring case, spaces and punctuation. */
        fun serialHit(truth: String, read: String): String {
            val want = normalise(truth)
            if (want.isEmpty()) return ""
            return normalise(read).contains(want).toString()
        }

        private fun normalise(text: String) = text.uppercase().filter { it.isLetterOrDigit() }

        private fun escape(value: String): String {
            val flat = value.replace("\r", " ").replace("\n", " / ")
            return if (flat.any { it == ',' || it == '"' }) "\"" + flat.replace("\"", "\"\"") + "\"" else flat
        }

        private fun parseLine(line: String): List<String> {
            val out = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    quoted && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { field.append('"'); i++ }
                    c == '"' -> quoted = !quoted
                    c == ',' && !quoted -> { out += field.toString(); field.clear() }
                    else -> field.append(c)
                }
                i++
            }
            out += field.toString()
            return out
        }
    }
}
