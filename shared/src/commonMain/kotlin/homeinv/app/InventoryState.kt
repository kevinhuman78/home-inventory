package homeinv.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import homeinv.core.catalog.CatalogIssue
import homeinv.core.catalog.CatalogValidator
import homeinv.core.catalog.CategoryCatalog
import homeinv.core.data.InventoryRepository
import homeinv.core.model.Item
import homeinv.core.model.ItemStatus
import homeinv.core.model.Room

/** Which screen is showing. Kept tiny on purpose: three screens in Phase 1. */
sealed interface Screen {
    data object Rooms : Screen
    data class RoomDetail(val roomId: String) : Screen
    data class EditItem(val roomId: String, val itemId: String?) : Screen
}

/**
 * The UI's view of the database. Every change goes through [InventoryRepository]
 * and is then re-read, so what is on screen is always what is stored — the
 * point of Phase 1's "force-kill and reopen" test.
 *
 * Database calls are synchronous and on the main thread for now; inventories in
 * Phase 1 are small. Move them off the main thread before the 500-item
 * performance pass in Phase 5.
 */
class InventoryState(
    private val repository: InventoryRepository,
    val catalog: CategoryCatalog,
) {
    var rooms by mutableStateOf(repository.rooms())
        private set
    var items by mutableStateOf(repository.allItems())
        private set
    var screen by mutableStateOf<Screen>(Screen.Rooms)

    fun itemsIn(roomId: String): List<Item> = items.filter { it.roomId == roomId }

    fun room(roomId: String): Room? = rooms.firstOrNull { it.id == roomId }

    fun item(itemId: String): Item? = items.firstOrNull { it.id == itemId }

    fun categoryName(key: String): String = catalog.template(key)?.displayName ?: key

    /** Handles the system back button. Returns false when there is nowhere to go back to. */
    fun back(): Boolean = when (val current = screen) {
        Screen.Rooms -> false
        is Screen.RoomDetail -> { screen = Screen.Rooms; true }
        is Screen.EditItem -> { screen = Screen.RoomDetail(current.roomId); true }
    }

    fun addRoom(name: String) = change { repository.addRoom(name) }

    fun renameRoom(roomId: String, name: String) = change { repository.renameRoom(roomId, name) }

    fun deleteRoom(roomId: String, moveItemsTo: String?, deleteItems: Boolean) = change {
        repository.deleteRoom(roomId, moveItemsTo = moveItemsTo, deleteItems = deleteItems)
        screen = Screen.Rooms
    }

    fun saveItem(item: Item?, roomId: String, edit: (Item) -> Item, newName: String, newCategory: String) = change {
        if (item == null) {
            val created = repository.addItem(roomId = roomId, name = newName, categoryKey = newCategory)
            repository.updateItem(edit(created))
        } else {
            repository.updateItem(edit(item))
        }
    }

    fun setStatus(itemId: String, status: ItemStatus) = change { repository.setStatus(itemId, status) }

    fun deleteItem(itemId: String) = change { repository.deleteItem(itemId) }

    private fun change(block: () -> Unit) {
        block()
        rooms = repository.rooms()
        items = repository.allItems()
    }

    companion object {
        /**
         * Installs the bundled catalogue if it is newer and valid (Appendix B.8),
         * then returns whichever catalogue is installed. A bad catalogue is never
         * half-applied: if validation finds errors, the installed one stays.
         */
        fun loadCatalogue(repository: InventoryRepository, bundledJson: String): CategoryCatalog {
            try {
                val bundled = CategoryCatalog.parse(bundledJson)
                val errors = CatalogValidator().validate(bundled).filter { it.severity == CatalogIssue.Severity.ERROR }
                if (errors.isEmpty()) {
                    repository.installCatalogueIfNewer(bundled.contentVersion, bundled.schemaVersion, bundledJson)
                }
            } catch (e: Exception) {
                // A bundled catalogue that fails to parse is never installed; the
                // installed one (if any) stays in use.
            }
            val installed = repository.installedCatalogueJson()
            return installed?.let { runCatching { CategoryCatalog.parse(it) }.getOrNull() }
                ?: CategoryCatalog.parse(bundledJson)
        }
    }
}
