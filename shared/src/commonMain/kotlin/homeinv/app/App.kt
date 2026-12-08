package homeinv.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import homeinv.core.catalog.CategoryCatalog
import homeinv.core.model.FieldValue
import homeinv.core.model.InventorySummary
import homeinv.core.model.Item
import homeinv.core.model.ItemStatus
import homeinv.core.model.Money
import homeinv.core.model.Room
import homeinv.core.model.ValueSource

/**
 * Shared UI for Android and iOS.
 *
 * This is the Phase 1/2 skeleton: rooms, the walk-the-room capture loop (with
 * the camera stubbed until the ML Kit and AVFoundation bridges land), the review
 * list and computed totals. The forms are not yet driven by the category
 * templates — that is Phase 3.
 */
@Composable
fun App() {
    MaterialTheme {
        val state = remember { InventoryState() }
        Surface(modifier = Modifier.fillMaxSize()) {
            val open = state.openRoom
            if (open == null) RoomsScreen(state) else RoomScreen(state, open)
        }
    }
}

/** In-memory for now; Room (Android) and SQLDelight (iOS) land in Phase 1's DB step. */
class InventoryState {
    val rooms = mutableStateListOf(
        Room(id = "living", name = "Living Room", sortOrder = 0),
        Room(id = "kitchen", name = "Kitchen", sortOrder = 1),
    )
    val items = mutableStateListOf<Item>()
    var openRoom by mutableStateOf<Room?>(null)

    fun capture(room: Room) {
        // Stand-in for the camera: in the real flow the shutter fires, the photo
        // is filed against the room, and recognition fills the draft.
        val next = items.size + 1
        items += Item(
            id = "draft-$next",
            roomId = room.id,
            categoryKey = "other",
            name = "Item $next",
            values = mapOf("replacement_value" to FieldValue("0", ValueSource.ESTIMATE)),
            status = ItemStatus.DRAFT,
        )
    }

    fun confirm(item: Item) {
        val index = items.indexOfFirst { it.id == item.id }
        if (index >= 0) items[index] = item.copy(status = ItemStatus.CONFIRMED)
    }

    fun itemsIn(room: Room): List<Item> = items.filter { it.roomId == room.id }
}

@Composable
private fun RoomsScreen(state: InventoryState) {
    val totals = InventorySummary.totalsByRoom(state.items)
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Home inventory", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "Whole home: ${InventorySummary.total(state.items).formatted()}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.rooms, key = { it.id }) { room ->
                Card(modifier = Modifier.fillMaxWidth().clickable { state.openRoom = room }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(room.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${state.itemsIn(room).size} items",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(
                            (totals[room.id] ?: Money.ZERO).formatted(),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomScreen(state: InventoryState, room: Room) {
    val roomItems = state.itemsIn(room)
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = { state.openRoom = null }) { Text("< Rooms") }
        Text(room.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "In this room: ${InventorySummary.total(roomItems).formatted()}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = { state.capture(room) }) { Text("Capture item") }
        Spacer(Modifier.height(16.dp))
        Text(
            "${InventorySummary.needsReview(roomItems).size} awaiting review",
            style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(roomItems, key = { it.id }) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(item.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (item.status == ItemStatus.DRAFT) "Draft — needs review" else "Confirmed",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (item.status == ItemStatus.DRAFT) {
                            OutlinedButton(onClick = { state.confirm(item) }) { Text("Confirm") }
                        }
                    }
                }
            }
        }
    }
}
