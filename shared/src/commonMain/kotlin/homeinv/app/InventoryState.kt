package homeinv.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import homeinv.core.catalog.CatalogIssue
import homeinv.core.catalog.CatalogValidator
import homeinv.core.catalog.CategoryCatalog
import homeinv.core.data.InventoryRepository
import homeinv.core.model.Item
import homeinv.core.model.ItemSearch
import homeinv.core.model.ItemStatus
import homeinv.core.model.PhotoRole
import homeinv.core.model.Room
import homeinv.core.photos.PhotoQuality
import homeinv.core.recognize.ImageRef

/** Which screen is showing. */
sealed interface Screen {
    data object Rooms : Screen
    data object AllItems : Screen
    data class RoomDetail(val roomId: String) : Screen

    /** [returnTo] is where Save and Back go; null means the item's room. */
    data class EditItem(val roomId: String, val itemId: String?, val returnTo: Screen? = null) : Screen

    /**
     * The camera. With no [itemId], every shot becomes a new draft item in the
     * room (Journey A); the room can be switched mid-session. With an [itemId],
     * the shot is added to that item in the given [role] and the camera closes.
     */
    data class Camera(val roomId: String, val itemId: String? = null, val role: PhotoRole = PhotoRole.FRONT) : Screen

    /**
     * The review card stack: one card per item in [itemIds], fixed when the
     * stack opened, starting at [index]. Finishing or Back goes to [returnTo].
     */
    data class Review(val itemIds: List<String>, val index: Int, val returnTo: Screen) : Screen
}

/** The most recent shot, kept so the user can retake it if it looks bad. */
data class LastShot(val itemId: String, val photoId: String, val quality: PhotoQuality?, val newItem: Boolean)

/**
 * The UI's view of the database. Every change goes through [InventoryRepository]
 * and is then re-read, so what is on screen is always what is stored.
 *
 * Database calls are synchronous and on the main thread for now. Move them off
 * the main thread before the 500-item performance pass in Phase 5.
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

    /** The last shot of this camera session, until it is kept, retaken or replaced. */
    var lastShot by mutableStateOf<LastShot?>(null)
        private set

    /** The all-items search box and its "needs review only" switch. */
    var searchQuery by mutableStateOf("")
    var onlyDrafts by mutableStateOf(false)

    fun itemsIn(roomId: String): List<Item> = items.filter { it.roomId == roomId }

    fun draftsIn(roomId: String): List<Item> = itemsIn(roomId).filter { it.status == ItemStatus.DRAFT }

    fun allDrafts(): List<Item> = items.filter { it.status == ItemStatus.DRAFT }

    fun room(roomId: String): Room? = rooms.firstOrNull { it.id == roomId }

    fun item(itemId: String): Item? = items.firstOrNull { it.id == itemId }

    fun categoryName(key: String): String = catalog.template(key)?.displayName ?: key

    /** The room the user last worked in (the most recently changed item's), for "Continue …". */
    val lastRoom: Room?
        get() = items.maxByOrNull { it.updatedAtEpochMillis }?.roomId?.let { room(it) }

    /** The all-items list after search and the needs-review switch. */
    fun searchResults(): List<Item> = items
        .filter { !onlyDrafts || it.status == ItemStatus.DRAFT }
        .filter { item ->
            ItemSearch.matches(item, searchQuery, listOfNotNull(room(item.roomId)?.name, categoryName(item.categoryKey)))
        }

    /** Handles the system back button. Returns false when there is nowhere to go back to. */
    fun back(): Boolean = when (val current = screen) {
        Screen.Rooms -> false
        Screen.AllItems -> { screen = Screen.Rooms; true }
        is Screen.RoomDetail -> { screen = Screen.Rooms; true }
        is Screen.EditItem -> { screen = current.returnTo ?: Screen.RoomDetail(current.roomId); true }
        is Screen.Camera -> { closeCamera(); true }
        is Screen.Review -> { screen = current.returnTo; true }
    }

    // Camera ------------------------------------------------------------------

    fun openCamera(roomId: String, itemId: String? = null, role: PhotoRole = PhotoRole.FRONT) {
        shotsThisSession = 0
        lastShot = null
        screen = Screen.Camera(roomId, itemId, role)
    }

    fun closeCamera() {
        val current = screen as? Screen.Camera ?: return
        lastShot = null
        screen = if (current.itemId != null) Screen.EditItem(current.roomId, current.itemId) else Screen.RoomDetail(current.roomId)
    }

    /** Walked into the next room mid-session: later shots go there. */
    fun switchCameraRoom(roomId: String) {
        val current = screen as? Screen.Camera ?: return
        if (current.itemId == null) screen = current.copy(roomId = roomId)
    }

    /** A photo from the camera: a new draft item, or an extra photo for an existing one. */
    fun photoTaken(photo: ImageRef) {
        val current = screen as? Screen.Camera ?: return
        var shot: LastShot? = null
        change {
            shot = if (current.itemId == null) {
                val draft = repository.addItem(roomId = current.roomId, name = "New item ${repository.itemCount(current.roomId) + 1}")
                val saved = repository.addPhoto(draft.id, PhotoRole.FRONT, photo.localPath, photo.widthPx, photo.heightPx)
                LastShot(draft.id, saved.id, photo.quality, newItem = true)
            } else {
                val saved = repository.addPhoto(current.itemId, current.role, photo.localPath, photo.widthPx, photo.heightPx)
                LastShot(current.itemId, saved.id, photo.quality, newItem = false)
            }
        }
        shotsThisSession += 1
        lastShot = shot
        // Adding one photo to an item: close straight away unless the photo looks bad.
        if (current.itemId != null && photo.quality?.ok != false) closeCamera()
    }

    /** "Retake": drop the last shot (and the draft it created) and stay in the camera. */
    fun retakeLastShot() {
        val shot = lastShot ?: return
        change {
            if (shot.newItem) repository.deleteItem(shot.itemId)
            else repository.deletePhoto(shot.photoId)?.let { onPhotosReleased(listOf(it)) }
        }
        shotsThisSession = (shotsThisSession - 1).coerceAtLeast(0)
        lastShot = null
    }

    /** "Keep": accept the last shot as it is. */
    fun keepLastShot() {
        lastShot = null
        val current = screen as? Screen.Camera ?: return
        if (current.itemId != null) closeCamera()
    }

    /** "Review now" from the camera: every draft in the room, then back to the room. */
    fun reviewFromCamera() {
        val current = screen as? Screen.Camera ?: return
        lastShot = null
        val drafts = draftsIn(current.roomId)
        screen = if (drafts.isEmpty()) Screen.RoomDetail(current.roomId)
        else Screen.Review(drafts.map { it.id }, 0, Screen.RoomDetail(current.roomId))
    }

    // Gallery -----------------------------------------------------------------

    /** Photos picked from the gallery for a room: one new draft each, then straight into review. */
    fun importAsNewItems(roomId: String, photos: List<ImageRef>) {
        if (photos.isEmpty()) return
        val ids = mutableListOf<String>()
        change {
            photos.forEach { photo ->
                val draft = repository.addItem(roomId = roomId, name = "New item ${repository.itemCount(roomId) + 1}")
                addPhotoFrom(draft.id, PhotoRole.FRONT, photo)
                ids += draft.id
            }
        }
        screen = Screen.Review(ids, 0, Screen.RoomDetail(roomId))
    }

    /** Photos picked from the gallery for one item, e.g. its receipt. */
    fun importPhotos(itemId: String, role: PhotoRole, photos: List<ImageRef>) {
        if (photos.isNotEmpty()) change { photos.forEach { addPhotoFrom(itemId, role, it) } }
    }

    /** Keeps the date the photo was taken, when its metadata has one: that date is evidence. */
    private fun addPhotoFrom(itemId: String, role: PhotoRole, photo: ImageRef) {
        val takenAt = photo.takenAtEpochMillis
        if (takenAt != null) repository.addPhoto(itemId, role, photo.localPath, photo.widthPx, photo.heightPx, takenAt)
        else repository.addPhoto(itemId, role, photo.localPath, photo.widthPx, photo.heightPx)
    }

    // Review ------------------------------------------------------------------

    fun openReview(items: List<Item>, returnTo: Screen) {
        if (items.isNotEmpty()) screen = Screen.Review(items.map { it.id }, 0, returnTo)
    }

    fun reviewMove(by: Int) {
        val current = screen as? Screen.Review ?: return
        screen = current.copy(index = (current.index + by).coerceIn(0, current.itemIds.size))
    }

    /** Saves the card's edits, as confirmed or still a draft, and moves to the next card. */
    fun reviewSave(edited: Item, confirm: Boolean) {
        change { repository.updateItem(edited.copy(status = if (confirm) ItemStatus.CONFIRMED else ItemStatus.DRAFT)) }
        reviewMove(1)
    }

    fun reviewDelete(itemId: String) {
        change { repository.deleteItem(itemId) }
        reviewMove(1)
    }

    // Rooms and items -----------------------------------------------------------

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

    /** Creates or updates an item; returns its id. */
    fun saveItem(item: Item?, roomId: String, edit: (Item) -> Item, newName: String, newCategory: String): String {
        var id = item?.id ?: ""
        change {
            if (item == null) {
                val created = repository.addItem(roomId = roomId, name = newName, categoryKey = newCategory)
                repository.updateItem(edit(created))
                id = created.id
            } else {
                repository.updateItem(edit(item))
            }
        }
        return id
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
