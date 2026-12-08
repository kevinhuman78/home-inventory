package homeinv.spike

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import homeinv.core.catalog.CategoryCatalog
import homeinv.core.recognize.LabelMatcher
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.sqrt
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Tier 1: ML Kit image labelling + text recognition, both bundled and offline. */
data class OnDeviceResult(
    val labels: List<Pair<String, Float>>,
    val ocrText: String,
)

class OnDeviceRecognisers(private val context: Context) {
    private val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun analyse(uri: Uri): OnDeviceResult {
        val image = InputImage.fromFilePath(context, uri)
        val labels = labeler.process(image).await()
            .map { it.text to it.confidence }
            .sortedByDescending { it.second }
        val text = textRecognizer.process(image).await().text
        return OnDeviceResult(labels, text)
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}

/**
 * The category the product would pick from tier 1 alone: the highest-confidence
 * label that the real synonym table recognises. "ambiguous:a|b" when two
 * categories tie (the app would ask), "none" when no label matches.
 */
fun categoryFromLabels(matcher: LabelMatcher, labels: List<Pair<String, Float>>): String {
    for ((text, _) in labels) {
        when (val result = matcher.match(text)) {
            is LabelMatcher.MatchResult.Matched -> return result.template.key
            is LabelMatcher.MatchResult.Ambiguous ->
                return "ambiguous:" + result.candidates.joinToString("|") { it.key }
            LabelMatcher.MatchResult.None -> continue
        }
    }
    return "none"
}

/** Resize to about one megapixel before anything leaves the phone (ROADMAP §4.4). */
fun jpegForCloud(context: Context, uri: Uri, maxPixels: Int = 1_000_000): ByteArray {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    // With inJustDecodeBounds, decodeStream always returns null and only fills
    // `bounds`, so check that the stream opened, not the return value.
    val opened = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
    if (!opened || bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("cannot read photo size")
    var sample = 1
    while ((bounds.outWidth / (sample * 2)).toLong() * (bounds.outHeight / (sample * 2)) >= maxPixels) {
        sample *= 2
    }
    val decoded = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: throw IOException("cannot decode photo")
    val scale = sqrt(maxPixels.toDouble() / (decoded.width.toDouble() * decoded.height)).coerceAtMost(1.0)
    val scaled = if (scale < 1.0) {
        Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
    } else {
        decoded
    }
    return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

/** Tier 2 candidate: one Claude Messages API call per photo. */
data class CloudResult(
    val category: String,
    val confidence: String?,
    val brand: String?,
    val modelNumber: String?,
    val serial: String?,
    val inputTokens: Int?,
    val outputTokens: Int?,
)

/**
 * Spike-only client. The product never ships a provider key (ROADMAP §6: calls
 * go through the app's own proxy); here the owner types a key into his own
 * phone for the length of the test.
 */
class ClaudeClient(private val apiKey: String, private val model: String) {

    fun classify(jpeg: ByteArray, catalog: CategoryCatalog): CloudResult {
        val categories = catalog.templates
            .filterNot { it.deprecated }
            .joinToString("\n") { "- ${it.key}: ${it.displayName}" }
        val prompt = """
            Identify the single main household item in this photo, for a home-inventory app.
            Choose its category from this list (reply with the key on the left):
            $categories
            If nothing fits, use "other".
            Reply with only a JSON object and no other text:
            {"category": "<key>", "confidence": "high|medium|low", "brand": string or null, "model_number": string or null, "serial_number": string or null}
            Fill brand, model_number and serial_number only if you can actually read them in the photo; otherwise null.
        """.trimIndent()

        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 1024)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "image")
                            putJsonObject("source") {
                                put("type", "base64")
                                put("media_type", "image/jpeg")
                                put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
                            }
                        }
                        addJsonObject {
                            put("type", "text")
                            put("text", prompt)
                        }
                    }
                }
            }
        }.toString()

        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
            setRequestProperty("content-type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("HTTP $code: ${response.take(300)}")

            val root = Json.parseToJsonElement(response).jsonObject
            val reply = root["content"]?.jsonArray
                ?.firstOrNull { it.jsonObject["type"]?.jsonPrimitive?.contentOrNull == "text" }
                ?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("reply had no text")
            val start = reply.indexOf('{')
            val end = reply.lastIndexOf('}')
            if (start < 0 || end <= start) throw IOException("reply was not JSON: ${reply.take(200)}")
            val answer = Json.parseToJsonElement(reply.substring(start, end + 1)).jsonObject

            fun field(key: String): String? =
                answer[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

            val usage = root["usage"]?.jsonObject
            return CloudResult(
                category = field("category") ?: "other",
                confidence = field("confidence"),
                brand = field("brand"),
                modelNumber = field("model_number"),
                serial = field("serial_number"),
                inputTokens = usage?.get("input_tokens")?.jsonPrimitive?.intOrNull,
                outputTokens = usage?.get("output_tokens")?.jsonPrimitive?.intOrNull,
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val ENDPOINT = "https://api.anthropic.com/v1/messages"
        const val DEFAULT_MODEL = "claude-haiku-5-5"
    }
}
