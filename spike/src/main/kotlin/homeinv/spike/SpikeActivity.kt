package homeinv.spike

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import homeinv.core.catalog.CategoryCatalog
import homeinv.core.recognize.LabelMatcher
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SpikeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Copied from spec/category-templates.v1.json at build time.
        val catalog = CategoryCatalog.parse(
            assets.open("category-templates.v1.json").bufferedReader().use { it.readText() },
        )
        val dir = File(getExternalFilesDir(null) ?: filesDir, "phase0")
        val log = Phase0Log(dir)
        val prefs = getSharedPreferences("phase0", MODE_PRIVATE)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { SpikeScreen(this, catalog, log, prefs) }
            }
        }
    }
}

/** Everything known about the photo being judged. */
private data class Shot(
    val file: File,
    val onDevice: OnDeviceResult,
    val mlkitCategory: String,
    val mlkitMs: Long,
    val cloud: CloudResult?,
    val cloudError: String?,
    val cloudMs: Long?,
)

@Composable
private fun SpikeScreen(
    activity: ComponentActivity,
    catalog: CategoryCatalog,
    log: Phase0Log,
    prefs: SharedPreferences,
) {
    val scope = rememberCoroutineScope()
    val matcher = remember { LabelMatcher(catalog) }
    val recognisers = remember { OnDeviceRecognisers(activity) }
    val authority = activity.packageName + ".files"

    var apiKey by remember { mutableStateOf(prefs.getString("apiKey", "").orEmpty()) }
    var model by remember { mutableStateOf(prefs.getString("model", null) ?: ClaudeClient.DEFAULT_MODEL) }
    var cloudOn by remember { mutableStateOf(prefs.getBoolean("cloudOn", true)) }
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var shot by remember { mutableStateOf<Shot?>(null) }
    var truth by remember { mutableStateOf<String?>(null) }
    var trueSerial by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var tally by remember { mutableStateOf(log.tally()) }
    var pickingTruth by remember { mutableStateOf(false) }

    fun name(key: String?): String = key?.let { catalog.template(it)?.displayName ?: it } ?: "—"

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val file = pendingPath?.let { File(it) }
        if (!taken || file == null || !file.exists()) {
            status = "No photo taken."
            return@rememberLauncherForActivityResult
        }
        busy = true
        shot = null
        truth = null
        trueSerial = ""
        status = "Recognising…"
        scope.launch {
            val uri: Uri = FileProvider.getUriForFile(activity, authority, file)
            try {
                val started = SystemClock.elapsedRealtime()
                val onDevice = withContext(Dispatchers.IO) { recognisers.analyse(uri) }
                val mlkitMs = SystemClock.elapsedRealtime() - started
                val mlkitCategory = categoryFromLabels(matcher, onDevice.labels)

                var cloud: CloudResult? = null
                var cloudError: String? = null
                var cloudMs: Long? = null
                if (cloudOn && apiKey.isNotBlank()) {
                    status = "Asking the cloud model…"
                    val cloudStart = SystemClock.elapsedRealtime()
                    try {
                        cloud = withContext(Dispatchers.IO) {
                            ClaudeClient(apiKey.trim(), model.trim()).classify(jpegForCloud(activity, uri), catalog)
                        }
                    } catch (e: Exception) {
                        cloudError = e.message ?: e.javaClass.simpleName
                    }
                    cloudMs = SystemClock.elapsedRealtime() - cloudStart
                }
                shot = Shot(file, onDevice, mlkitCategory, mlkitMs, cloud, cloudError, cloudMs)
                status = "Now pick what the item really is."
            } catch (e: Exception) {
                status = "Recognition failed: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Phase 0 recognition test", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "Photograph one item, say what it really is, save. Aim: 50 items around the home.",
            style = MaterialTheme.typography.bodyMedium,
        )

        TallyCard(tally)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cloud model call", Modifier.weight(1f))
                    Switch(checked = cloudOn, onCheckedChange = {
                        cloudOn = it
                        prefs.edit().putBoolean("cloudOn", it).apply()
                    })
                }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        prefs.edit().putString("apiKey", it).apply()
                    },
                    label = { Text("Anthropic API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = {
                        model = it
                        prefs.edit().putString("model", it).apply()
                    },
                    label = { Text("Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "The key stays on this phone (not backed up). Spike only: the real app will go through its own server.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Button(
            enabled = !busy,
            onClick = {
                val file = File(log.dir, "shot_${System.currentTimeMillis()}.jpg")
                pendingPath = file.absolutePath
                takePicture.launch(FileProvider.getUriForFile(activity, authority, file))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Working…" else "Take photo") }

        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodyMedium)

        shot?.let { current ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("On-device (ML Kit), ${current.mlkitMs} ms", fontWeight = FontWeight.SemiBold)
                    Text("Category: ${categoryLabel(current.mlkitCategory, ::name)}")
                    Text(
                        "Labels: " + current.onDevice.labels.take(5)
                            .joinToString { "${it.first} ${"%.2f".format(it.second)}" }
                            .ifEmpty { "none" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Text read: " + current.onDevice.ocrText.replace("\n", " / ").take(160).ifEmpty { "none" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    HorizontalDivider()
                    when {
                        current.cloud != null -> {
                            val c = current.cloud
                            Text("Cloud (${model.trim()}), ${current.cloudMs} ms", fontWeight = FontWeight.SemiBold)
                            Text("Category: ${name(c.category)} (${c.confidence ?: "?"})")
                            Text(
                                "Brand: ${c.brand ?: "—"} · Model: ${c.modelNumber ?: "—"} · Serial: ${c.serial ?: "—"}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        current.cloudError != null -> Text("Cloud call failed: ${current.cloudError}")
                        else -> Text("Cloud call off (switch it on and add a key to compare).")
                    }
                }
            }

            OutlinedButton(onClick = { pickingTruth = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (truth == null) "What is it really? Pick a category" else "Really: ${name(truth)} (change)")
            }
            OutlinedTextField(
                value = trueSerial,
                onValueChange = { trueSerial = it },
                label = { Text("True serial number (label photos only, optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = truth != null && !busy,
                onClick = {
                    val c = current.cloud
                    log.append(
                        Phase0Log.Entry(
                            photo = current.file.name,
                            truth = truth!!,
                            mlkitCategory = current.mlkitCategory,
                            mlkitLabels = current.onDevice.labels.take(5)
                                .joinToString("; ") { "${it.first} ${"%.2f".format(it.second)}" },
                            mlkitMs = current.mlkitMs,
                            ocrText = current.onDevice.ocrText,
                            cloudCategory = c?.category,
                            cloudConfidence = c?.confidence,
                            cloudBrand = c?.brand,
                            cloudModelNumber = c?.modelNumber,
                            cloudSerial = c?.serial,
                            cloudMs = current.cloudMs,
                            cloudInputTokens = c?.inputTokens,
                            cloudOutputTokens = c?.outputTokens,
                            cloudError = current.cloudError,
                            trueSerial = trueSerial.trim(),
                        ),
                    )
                    tally = log.tally()
                    status = "Saved item ${tally.items}."
                    shot = null
                    truth = null
                    trueSerial = ""
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save result") }
        }

        OutlinedButton(
            onClick = {
                val uri = FileProvider.getUriForFile(activity, authority, log.csv)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activity.startActivity(Intent.createChooser(send, "Share the Phase 0 log"))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Share log (CSV)") }
    }

    if (pickingTruth) {
        AlertDialog(
            onDismissRequest = { pickingTruth = false },
            confirmButton = { TextButton(onClick = { pickingTruth = false }) { Text("Cancel") } },
            title = { Text("What is it really?") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(catalog.templates.filterNot { it.deprecated }) { template ->
                        Text(
                            template.displayName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    truth = template.key
                                    pickingTruth = false
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            },
        )
    }
}

private fun categoryLabel(key: String, name: (String?) -> String): String = when {
    key == "none" -> "no match (would fall back to Something else)"
    key.startsWith("ambiguous:") ->
        "ambiguous, app would ask: " + key.removePrefix("ambiguous:").split("|").joinToString(" or ") { name(it) }
    else -> name(key)
}

@Composable
private fun TallyCard(tally: Phase0Log.Tally) {
    fun pct(part: Int, whole: Int) = if (whole == 0) "—" else "${part * 100 / whole}%"
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Items logged: ${tally.items} / 50", fontWeight = FontWeight.SemiBold)
            Text("On-device right: ${tally.mlkitRight} (${pct(tally.mlkitRight, tally.items)}) — target 80%")
            Text("Cloud right: ${tally.cloudRight} of ${tally.cloudTried} (${pct(tally.cloudRight, tally.cloudTried)})")
            Text("Either right: ${tally.eitherRight} (${pct(tally.eitherRight, tally.items)})")
            if (tally.serialPhotos > 0) {
                Text(
                    "Serial plates: on-device read ${tally.ocrSerialHits}/${tally.serialPhotos} " +
                        "(${pct(tally.ocrSerialHits, tally.serialPhotos)}, target 90%) · cloud ${tally.cloudSerialHits}/${tally.serialPhotos}",
                )
            }
            if (tally.cloudTried > 0) {
                Text(
                    "Cloud tokens per item: ~${tally.cloudInputTokens / tally.cloudTried} in, " +
                        "~${tally.cloudOutputTokens / tally.cloudTried} out",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
