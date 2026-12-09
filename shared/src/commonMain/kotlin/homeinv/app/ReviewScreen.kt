package homeinv.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import homeinv.core.model.Item
import homeinv.core.model.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The review card stack (Journey A, steps 7–8): one card per draft, the
 * photo large, the few fields that matter most. Confirm, or Later to leave it
 * in "needs review" — nothing blocks progress. Swipe left for Later, right to
 * go back a card. Recognition will pre-fill these cards in Phase 3.
 */
@Composable
internal fun ReviewScreen(state: InventoryState, platform: PlatformServices, screen: Screen.Review) {
    if (screen.index >= screen.itemIds.size) {
        ReviewDone(state, screen)
        return
    }
    val item = state.item(screen.itemIds[screen.index])
    if (item == null) {
        // Deleted since the stack opened: skip it.
        LaunchedEffect(screen) { state.reviewMove(1) }
        return
    }
    ReviewCard(state, platform, screen, item)
}

@Composable
private fun ReviewCard(state: InventoryState, platform: PlatformServices, screen: Screen.Review, item: Item) {
    var name by remember(item.id) { mutableStateOf(item.name) }
    var categoryKey by remember(item.id) { mutableStateOf(item.categoryKey) }
    var value by remember(item.id) { mutableStateOf(item.replacementValue()?.let { plainMoney(it) } ?: "") }
    var brand by remember(item.id) { mutableStateOf(item.value("brand")?.raw ?: "") }
    var serial by remember(item.id) { mutableStateOf(item.value("serial_number")?.raw ?: "") }
    var pickingCategory by remember(item.id) { mutableStateOf(false) }
    var drag by remember(item.id) { mutableStateOf(0f) }
    val parsedValue = Money.parse(value)
    val valueOk = value.isBlank() || parsedValue != null

    fun edited() = applyEdits(item, name, categoryKey, parsedValue, brand, serial)
    fun later() { if (valueOk) state.reviewSave(edited(), confirm = false) else state.reviewMove(1) }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { state.back() }) { Text("< Done reviewing") }
            Box(Modifier.weight(1f))
            Text("${screen.index + 1} of ${screen.itemIds.size}", style = MaterialTheme.typography.labelLarge)
        }
        Text(state.room(item.roomId)?.name ?: "", style = MaterialTheme.typography.labelMedium)

        val photo = item.photos.firstOrNull()
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .offset { IntOffset(drag.roundToInt(), 0) }
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(item.id) {
                    val threshold = 96.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val distance = drag
                            drag = 0f
                            if (distance < -threshold) later() else if (distance > threshold) state.reviewMove(-1)
                        },
                        onDragCancel = { drag = 0f },
                    ) { change, amount ->
                        change.consume()
                        drag += amount
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) BigPhoto(platform, photo.path) else Text("No photo")
        }
        Text("Swipe left for later, right to go back", style = MaterialTheme.typography.labelSmall)

        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("What is it?") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { pickingCategory = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Category: ${state.categoryName(categoryKey)}")
        }
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text("Replacement value ($)") },
            isError = !valueOk,
            supportingText = { if (!valueOk) Text("Use a number like 1,250 or 1250.99") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = serial, onValueChange = { serial = it }, label = { Text("Serial number") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { later() }, modifier = Modifier.weight(1f)) { Text("Later") }
            Button(
                enabled = valueOk,
                onClick = { state.reviewSave(edited(), confirm = true) },
                modifier = Modifier.weight(1f),
            ) { Text("Confirm") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = {
                if (valueOk) state.saveItem(item, item.roomId, edit = { edited() }, newName = name, newCategory = categoryKey)
                state.screen = Screen.EditItem(item.roomId, item.id, returnTo = screen)
            }) { Text("More details…") }
            TextButton(onClick = { state.reviewDelete(item.id) }) { Text("Delete") }
        }
    }

    if (pickingCategory) {
        CategoryPicker(state, onPick = { categoryKey = it; pickingCategory = false }, onDismiss = { pickingCategory = false })
    }
}

@Composable
private fun BigPhoto(platform: PlatformServices, path: String) {
    val small = remember(path) { platform.thumbnail(path) }
    val large by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.Default) { platform.displayImage(path, 1280) }
    }
    val bitmap = large ?: small
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = "Item photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Text("photo")
    }
}

@Composable
private fun ReviewDone(state: InventoryState, screen: Screen.Review) {
    val stillDraft = screen.itemIds.mapNotNull { state.item(it) }.filter { it.status == homeinv.core.model.ItemStatus.DRAFT }
    val roomId = (screen.returnTo as? Screen.RoomDetail)?.roomId
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Review done", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            if (stillDraft.isEmpty()) "Every item in this stack is confirmed."
            else "${stillDraft.size} left for later. They stay in \"needs review\".",
        )
        if (stillDraft.isNotEmpty()) {
            OutlinedButton(onClick = { state.openReview(stillDraft, screen.returnTo) }) { Text("Go through those ${stillDraft.size} again") }
        }
        if (roomId != null && state.room(roomId) != null) {
            Button(onClick = { state.openCamera(roomId) }) { Text("Keep capturing in ${state.room(roomId)?.name}") }
        }
        TextButton(onClick = { state.screen = screen.returnTo }) { Text("Back") }
    }
}
