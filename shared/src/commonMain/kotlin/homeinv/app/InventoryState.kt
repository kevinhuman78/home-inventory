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
import homeinv.core.model.PhotoRole
import homeinv.core.model.Room
import homeinv.core.recognize.ImageRef

/** Which screen is showing. Kept tiny on purpose: three screens in Phase 1. */
sealed interface Screen {
    data object Rooms : Screen
    data class RoomDetail(val roomId: String) : Screen
    data class EditItem(val roomId: String, val itemId: String?) : Screen

    /**
     * The camera. With no [itemId], every shot becomes a new draft item in the
     * room (the start of Journey A). With an [itemId], the shot is added to that
     * item in the given [role] and the camera closes.
     */
    data class Camera(val roomId: String, val itemId: String? = null, val role: PhotoRole = PhotoRole.FRONT) : Screen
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
    /** Called with photo paths no item uses any more, so the platform can delete the files. */
    private val onPhotosReleased: (List<String>) -> Unit = {},
) {
    var rooms by mutableStateOf(repository.rooms())
        private set
    var items by mutableStateOf(repository.allItems())
        private set
    var screen by mutableStateOf<Screen>(Screen.Rooms)

    /** Photos taken in the current camera session, for the on-screen counter. */
    var shotsThisSession by mutableStateOf(0)
        private set

    fun itemsIn(roomId: String): List<Item> = items.filter { it.roomId == roomId }

    fun room(roomId: String): Room? = rooms.firstOrNull { it.id == roomId }

    fun item(itemId: String): Item? = items.firstOrNull { it.id == itemId }

    fun categoryName(key: String): String = catalog.template(key)?.displayName ?: key

    /** Handles the system back button. Returns false when there is nowhere to go back to. */
    fun back(): Boolean = when (val current = screen) {
        Screen.Rooms -> false
        is Screen.RoomDetail -> { screen = Screen.Rooms; true }
        is Screen.EditItem -> { screen = Screen.RoomDetail(current.roomId); true }
        is Screen.Camera -> { closeCamera(); true }
    }

    fun openCamera(roomId: String, itemId: String? = null, role: PhotoRole = PhotoRole.FRONT) {
        shotsThisSession = 0
        screen = Screen.Camera(roomId, itemId, role)
    }

    fun closeCamera() {
        val current = screen as? Screen.Camera ?: return
        screen = if (current.itemId != null) Screen.EditItem(current.roomId, current.itemId) else Screen.RoomDetail(current.roomId)
    }

    /** A photo from the camera: a new draft item, or an extra photo for an existing one. */
    fun photoTaken(photo: ImageRef) {
        val current = screen as? Screen.Camera ?: return
        change {
            if (current.itemId == null) {
                val draft = repository.addItem(roomId = current.roomId, name = "New item ${repository.itemCount(current.roomId) + 1}")
                repository.addPhoto(draft.id, PhotoRole.FRONT, photo.localPath, photo.widthPx, photo.heightPx)
            } else {
                repository.addPhoto(current.itemId, current.role, photo.localPath, photo.widthPx, photo.heightPx)
            }
        }
        shotsThisSession += 1
        if (current.itemId != null) closeCamera()
    }

    fun deletePhoto(photoId: String) = change {
        repository.deletePhoto(photoId)?.let { onPhotosReleased(listOf(it)) }
    }

    /** Hard-deletes what was deleted more than 30 days ago, and releases its photo files. */
    fun purgeOldDeletions() = change {
        val released = repository.purgeDeleted()
        if (released.isNotEmpty()) onPhotosReleased(released)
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
