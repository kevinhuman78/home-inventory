package homeinv.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import homeinv.core.model.PhotoRole

private val Scrim = Color.Black.copy(alpha = 0.55f)
private val panel = Modifier.background(Scrim, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)

/**
 * What the shared UI draws over the viewfinder (Journey A): the room — one tap
 * to switch it mid-session — the running count, a retake prompt when the last
 * photo looks dark or blurry, and "Review now".
 */
@Composable
internal fun CaptureOverlay(state: InventoryState, cam: Screen.Camera) {
    val itemMode = cam.itemId != null
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(panel.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (itemMode) {
                    val item = cam.itemId?.let { state.item(it) }
                    Column {
                        Text(roleCaption(cam.role) + " · " + (item?.name ?: ""), color = Color.White, fontWeight = FontWeight.SemiBold)
                        if (cam.role == PhotoRole.LABEL) {
                            val prompt = item?.let { state.catalog.template(it.categoryKey)?.labelPhotoPrompt }
                            Text(prompt ?: "The sticker or plate with the model and serial number", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    RoomSwitcher(state, cam)
                }
            }
            if (!itemMode) Text("${state.shotsThisSession} taken", color = Color.White)
            TextButton(onClick = { if (itemMode && state.lastShot != null) state.keepLastShot() else state.closeCamera() }) {
                Text("Done", color = Color.White)
            }
        }

        Spacer(Modifier.weight(1f))

        val shot = state.lastShot
        val quality = shot?.quality
        if (quality != null && !quality.ok) {
            Column(panel.fillMaxWidth()) {
                Text(
                    if (quality.tooDark) "That photo looks too dark. Turn on a light, or retake it?" else "That photo looks blurry. Hold steady and retake it?",
                    color = Color.White,
                )
                // Shown while the thresholds are being calibrated on real photos.
                Text("brightness ${quality.brightness} · sharpness ${quality.sharpness}", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { state.retakeLastShot() }) { Text("Retake") }
                    OutlinedButton(onClick = { state.keepLastShot() }) { Text("Keep it", color = Color.White) }
                }
            }
        }

        if (!itemMode) {
            val drafts = state.draftsIn(cam.roomId).size
            if (drafts > 0) {
                Row(panel.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (drafts >= 5) "$drafts photos ready to review" else "Keep going, or review now",
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = { state.reviewFromCamera() }) { Text("Review now ($drafts)") }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun RoomSwitcher(state: InventoryState, cam: Screen.Camera) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text((state.room(cam.roomId)?.name ?: "Room") + " ▾", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("Now photographing in…", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelMedium)
            state.rooms.forEach { room ->
                DropdownMenuItem(
                    text = { Text(if (room.id == cam.roomId) "✓ ${room.name}" else room.name) },
                    onClick = { state.switchCameraRoom(room.id); open = false },
                )
            }
        }
    }
}

/** What a photo is for, in words. */
internal fun roleCaption(role: PhotoRole): String = when (role) {
    PhotoRole.FRONT -> "Main photo"
    PhotoRole.LABEL -> "Label / serial"
    PhotoRole.RECEIPT -> "Receipt"
    PhotoRole.DETAIL -> "Detail"
}
