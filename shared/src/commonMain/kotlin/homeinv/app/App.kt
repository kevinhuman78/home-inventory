package homeinv.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import homeinv.core.model.FieldValue
import homeinv.core.model.InventorySummary
import homeinv.core.model.Item
import homeinv.core.model.ItemStatus
import homeinv.core.model.Money
import homeinv.core.model.PhotoRole
import homeinv.core.model.Room
import homeinv.core.model.ValueSource

/**
 * Shared UI for Android and iOS: rooms, the walk-the-room capture session, the
 * review card stack, all items with search, and the item editor. Forms driven
 * by the category templates and recognition arrive in Phase 3.
 */
@Composable
fun App(state: InventoryState, platform: PlatformServices) {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            val current = state.screen
            if (current is Screen.Camera) {
                // Full screen, edge to edge: the camera handles its own insets.
                platform.Camera(
                    onPhoto = { state.photoTaken(it) },
                    onClose = { state.closeCamera() },
                    overlay = { CaptureOverlay(state, current) },
                )
            } else Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                when (val screen = state.screen) {
                    Screen.Rooms -> RoomsScreen(state)
                    Screen.AllItems -> AllItemsScreen(state, platform)
                    is Screen.Camera -> Unit
                    is Screen.Review -> ReviewScreen(state, platform, screen)
                    is Screen.RoomDetail -> {
                        val room = state.room(screen.roomId)
                        if (room != null) {
                            RoomScreen(state, platform, room)
                        } else {
                            // The room was deleted (or archived) while open: go back to the list.
                            LaunchedEffect(screen) { state.screen = Screen.Rooms }
                        }
                    }
                    is Screen.EditItem -> ItemEditor(state, platform, screen, screen.itemId?.let { state.item(it) })
                }
            }
        }
    }
}

// Rooms ---------------------------------------------------------------------

@Composable
private fun RoomsScreen(state: InventoryState) {
    var adding by remember { mutableStateOf(false) }
    val totals = InventorySummary.totalsByRoom(state.items)

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("BeforeTheLoss", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "${state.items.size} items · whole home ${InventorySummary.total(state.items).formatted()}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))
        val drafts = state.allDrafts()
        val last = state.lastRoom
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (last != null) {
                Button(onClick = { state.openCamera(last.id) }, modifier = Modifier.fillMaxWidth()) { Text("Continue capturing in ${last.name}") }
            }
            if (drafts.isNotEmpty()) {
                OutlinedButton(onClick = { state.openReview(drafts, Screen.Rooms) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Review ${drafts.size} item${if (drafts.size == 1) "" else "s"} that need it")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { adding = true }, modifier = Modifier.weight(1f)) { Text("Add room") }
                OutlinedButton(
                    enabled = state.rooms.isNotEmpty(),
                    onClick = {
                        val roomId = (last ?: state.rooms.first()).id
                        state.screen = Screen.EditItem(roomId, null, returnTo = Screen.Rooms)
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("New item") }
            }
            OutlinedButton(enabled = state.items.isNotEmpty(), onClick = { state.screen = Screen.AllItems }, modifier = Modifier.fillMaxWidth()) {
                Text("All items and search")
            }
        }
        Spacer(Modifier.height(12.dp))
        if (state.rooms.isEmpty()) {
            Text("No rooms yet. Add your first room to start.", style = MaterialTheme.typography.bodyMedium)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.rooms, key = { it.id }) { room ->
                Card(Modifier.fillMaxWidth().clickable { state.screen = Screen.RoomDetail(room.id) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(room.name, style = MaterialTheme.typography.titleMedium)
                            val toReview = state.draftsIn(room.id).size
                            Text(
                                "${state.itemsIn(room.id).size} items" + if (toReview > 0) " · $toReview to review" else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text((totals[room.id] ?: Money.ZERO).formatted(), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }

    if (adding) {
        AddRoomDialog(
            existing = state.rooms.map { it.name },
            onAdd = { name -> state.addRoom(name); adding = false },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun AddRoomDialog(existing: List<String>, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    // Every preset stays available: a second "Bedroom" becomes "Bedroom 2".
    val presets = Room.PRESETS.map { Room.nextAvailableName(it, existing) }
    val typedName = Room.nextAvailableName(name, existing)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New room") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Room name") },
                    supportingText = { if (name.isNotBlank() && typedName != name.trim()) Text("Will be added as \"$typedName\"") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (presets.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Or pick one:", style = MaterialTheme.typography.labelMedium)
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                        presets.forEach { preset ->
                            TextButton(onClick = { onAdd(preset) }) { Text(preset) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onAdd(name) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RoomScreen(state: InventoryState, platform: PlatformServices, room: Room) {
    val roomItems = state.itemsIn(room.id)
    var menuOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { state.screen = Screen.Rooms }) { Text("< Rooms") }
            Spacer(Modifier.weight(1f))
            Box {
                TextButton(onClick = { menuOpen = true }) { Text("Room ▾") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; renaming = true })
                    DropdownMenuItem(text = { Text("Delete room…") }, onClick = { menuOpen = false; deleting = true })
                }
            }
        }
        Text(room.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "${roomItems.size} items · ${InventorySummary.total(roomItems).formatted()} · " +
                "${InventorySummary.needsReview(roomItems).size} to review",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = { state.openCamera(room.id) }, modifier = Modifier.fillMaxWidth()) {
            Text("Capture items")
        }
        val pickForRoom = platform.rememberGalleryPicker { photos -> state.importAsNewItems(room.id, photos) }
        OutlinedButton(onClick = pickForRoom, modifier = Modifier.fillMaxWidth()) {
            Text("Add from gallery")
        }
        val roomDrafts = state.draftsIn(room.id)
        if (roomDrafts.isNotEmpty()) {
            OutlinedButton(onClick = { state.openReview(roomDrafts, Screen.RoomDetail(room.id)) }, modifier = Modifier.fillMaxWidth()) {
                Text("Review ${roomDrafts.size} item${if (roomDrafts.size == 1) "" else "s"}")
            }
        }
        OutlinedButton(onClick = { state.screen = Screen.EditItem(room.id, null) }, modifier = Modifier.fillMaxWidth()) {
            Text("Add item by hand")
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(roomItems, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth().clickable { state.screen = Screen.EditItem(room.id, item.id) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item.photos.firstOrNull()?.let { photo ->
                            PhotoThumb(platform, photo.path, 56)
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                state.categoryName(item.categoryKey) +
                                    if (item.status == ItemStatus.DRAFT) " · needs review" else " · confirmed",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(item.replacementValue()?.formatted() ?: "—", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(room.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename room") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { state.renameRoom(room.id, name); renaming = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }

    if (deleting) {
        val others = state.rooms.filter { it.id != room.id }
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${room.name}?") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (roomItems.isEmpty()) {
                        Text("The room is empty. You can undo this for 30 days.")
                    } else {
                        Text("It holds ${roomItems.size} items. Move them first, or delete them with the room (recoverable for 30 days).")
                        Spacer(Modifier.height(8.dp))
                        others.forEach { other ->
                            OutlinedButton(
                                onClick = { state.deleteRoom(room.id, moveItemsTo = other.id, deleteItems = false); deleting = false },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Move items to ${other.name}") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { state.deleteRoom(room.id, moveItemsTo = null, deleteItems = true); deleting = false }) {
                    Text(if (roomItems.isEmpty()) "Delete" else "Delete room and items")
                }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

// Items ---------------------------------------------------------------------

@Composable
private fun ItemEditor(state: InventoryState, platform: PlatformServices, screen: Screen.EditItem, item: Item?) {
    val roomId = screen.roomId
    var name by remember(item?.id) { mutableStateOf(item?.name ?: "") }
    var categoryKey by remember(item?.id) { mutableStateOf(item?.categoryKey ?: "other") }
    var value by remember(item?.id) { mutableStateOf(item?.replacementValue()?.let { plainMoney(it) } ?: "") }
    var brand by remember(item?.id) { mutableStateOf(item?.value("brand")?.raw ?: "") }
    var serial by remember(item?.id) { mutableStateOf(item?.value("serial_number")?.raw ?: "") }
    var targetRoom by remember(item?.id) { mutableStateOf(item?.roomId ?: roomId) }
    var confirmed by remember(item?.id) { mutableStateOf(item?.status == ItemStatus.CONFIRMED) }
    var pickingCategory by remember { mutableStateOf(false) }
    var pickingRoom by remember { mutableStateOf(false) }
    val parsedValue = Money.parse(value)
    val valueOk = value.isBlank() || parsedValue != null
    val leaveTo = screen.returnTo
    val pickPhotos = platform.rememberGalleryPicker { photos -> item?.let { state.importPhotos(it.id, PhotoRole.FRONT, photos) } }
    val pickReceipts = platform.rememberGalleryPicker { photos -> item?.let { state.importPhotos(it.id, PhotoRole.RECEIPT, photos) } }

    fun save(): String = state.saveItem(
        item = item,
        roomId = targetRoom,
        newName = name,
        newCategory = categoryKey,
        edit = { base ->
            applyEdits(base, name, categoryKey, parsedValue, brand, serial).copy(
                roomId = targetRoom,
                status = if (confirmed) ItemStatus.CONFIRMED else ItemStatus.DRAFT,
            )
        },
    )

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = { state.back() }) {
            Text("< " + when (leaveTo) {
                Screen.Rooms -> "Rooms"
                Screen.AllItems -> "All items"
                is Screen.Review -> "Review"
                else -> state.room(roomId)?.name ?: "Back"
            })
        }
        Text(if (item == null) "New item" else "Edit item", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)

        if (item != null) {
            Text("Photos", style = MaterialTheme.typography.titleSmall)
            if (item.photos.isEmpty()) Text("No photos yet.", style = MaterialTheme.typography.bodySmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(item.photos, key = { it.id }) { photo ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PhotoThumb(platform, photo.path, 96)
                        Text(roleCaption(photo.role), style = MaterialTheme.typography.labelSmall)
                        TextButton(onClick = { state.deletePhoto(photo.id) }) { Text("Remove") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { state.openCamera(item.roomId, item.id, PhotoRole.FRONT) }) { Text("Add photo") }
                OutlinedButton(onClick = { state.openCamera(item.roomId, item.id, PhotoRole.LABEL) }) { Text("Add label photo") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = pickPhotos) { Text("Photo from gallery") }
                TextButton(onClick = pickReceipts) { Text("Receipt from gallery") }
            }
            HorizontalDivider()
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
        OutlinedButton(onClick = { pickingRoom = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Room: ${state.room(targetRoom)?.name ?: "—"}")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Reviewed and confirmed", Modifier.weight(1f))
            Switch(checked = confirmed, onCheckedChange = { confirmed = it })
        }

        if (item == null) {
            // Journey B: create the item, then photograph it.
            Button(enabled = valueOk && name.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                val id = save()
                state.openCamera(targetRoom, id, PhotoRole.FRONT)
            }) { Text("Save and take a photo") }
            OutlinedButton(enabled = valueOk, modifier = Modifier.fillMaxWidth(), onClick = {
                save()
                state.screen = leaveTo ?: Screen.RoomDetail(targetRoom)
            }) { Text("Save without a photo") }
        } else {
            Button(enabled = valueOk, modifier = Modifier.fillMaxWidth(), onClick = {
                save()
                state.screen = leaveTo ?: Screen.RoomDetail(targetRoom)
            }) { Text("Save") }
            HorizontalDivider()
            TextButton(onClick = { state.deleteItem(item.id); state.screen = leaveTo ?: Screen.RoomDetail(roomId) }) {
                Text("Delete item (recoverable for 30 days)")
            }
        }
    }

    if (pickingCategory) {
        CategoryPicker(state, onPick = { categoryKey = it; pickingCategory = false }, onDismiss = { pickingCategory = false })
    }

    if (pickingRoom) {
        AlertDialog(
            onDismissRequest = { pickingRoom = false },
            title = { Text("Which room?") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(state.rooms) { room ->
                        Text(room.name, Modifier.fillMaxWidth().clickable { targetRoom = room.id; pickingRoom = false }.padding(vertical = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingRoom = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun CategoryPicker(state: InventoryState, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What is it?") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(state.catalog.templates.filterNot { it.deprecated }) { template ->
                    Text(
                        template.displayName,
                        Modifier.fillMaxWidth().clickable { onPick(template.key) }.padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// All items ------------------------------------------------------------------

@Composable
private fun AllItemsScreen(state: InventoryState, platform: PlatformServices) {
    val results = state.searchResults()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = { state.screen = Screen.Rooms }) { Text("< Rooms") }
        Text("All items", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { state.searchQuery = it },
            label = { Text("Search name, brand, serial, room…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Only items that need review", Modifier.weight(1f))
            Switch(checked = state.onlyDrafts, onCheckedChange = { state.onlyDrafts = it })
        }
        Text(
            "${results.size} of ${state.items.size} items · ${InventorySummary.total(results).formatted()}",
            style = MaterialTheme.typography.bodyMedium,
        )
        val drafts = results.filter { it.status == ItemStatus.DRAFT }
        if (drafts.isNotEmpty()) {
            OutlinedButton(onClick = { state.openReview(drafts, Screen.AllItems) }, modifier = Modifier.fillMaxWidth()) {
                Text("Review ${drafts.size} of these")
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth().clickable { state.screen = Screen.EditItem(item.roomId, item.id, returnTo = Screen.AllItems) }) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        item.photos.firstOrNull()?.let { photo ->
                            PhotoThumb(platform, photo.path, 48)
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                (state.room(item.roomId)?.name ?: "") + " · " + state.categoryName(item.categoryKey) +
                                    if (item.status == ItemStatus.DRAFT) " · needs review" else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(item.replacementValue()?.formatted() ?: "—", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoThumb(platform: PlatformServices, path: String, sizeDp: Int) {
    val bitmap = remember(path) { platform.thumbnail(path) }
    val modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(8.dp))
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = "Item photo", contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { Text("photo", style = MaterialTheme.typography.labelSmall) }
    }
}

/** The fields the review card and the editor share, applied to [base]. */
internal fun applyEdits(base: Item, name: String, categoryKey: String, value: Money?, brand: String, serial: String): Item {
    val values = base.values.toMutableMap()
    values.setOrRemove("replacement_value", value?.minorUnits?.toString(), base.values["replacement_value"])
    values.setOrRemove("brand", brand.trim(), base.values["brand"])
    values.setOrRemove("serial_number", serial.trim().uppercase(), base.values["serial_number"])
    return base.copy(name = name.ifBlank { base.name }, categoryKey = categoryKey, values = values)
}

/**
 * Typed values are the user's. An unchanged value keeps its original source,
 * so an estimate the user merely looked at stays labelled as an estimate.
 */
private fun MutableMap<String, FieldValue>.setOrRemove(key: String, raw: String?, previous: FieldValue?) {
    when {
        raw.isNullOrBlank() -> remove(key)
        previous?.raw == raw -> put(key, previous)
        else -> put(key, FieldValue(raw, ValueSource.USER))
    }
}

/** 123456 minor units → "1234.56" for editing (no currency sign, no grouping). */
internal fun plainMoney(money: Money): String {
    val cents = money.minorUnits % 100
    return "${money.minorUnits / 100}.${cents.toString().padStart(2, '0')}"
}
