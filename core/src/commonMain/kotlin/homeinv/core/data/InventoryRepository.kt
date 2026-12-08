package homeinv.core.data

import app.cash.sqldelight.db.SqlDriver
import homeinv.core.db.BeforeTheLossDatabase
import homeinv.core.model.FieldValue
import homeinv.core.model.Item
import homeinv.core.model.ItemPhoto
import homeinv.core.model.ItemStatus
import homeinv.core.model.PhotoRole
import homeinv.core.model.Room
import homeinv.core.model.ValueSource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * The single way the app reads and writes rooms and items (ROADMAP §5).
 *
 * Platform code only supplies a [SqlDriver]: AndroidSqliteDriver on Android,
 * NativeSqliteDriver on iOS, an in-memory JDBC driver in tests. Everything
 * else (soft delete, sources on values, room moves) is decided here once.
 */
class InventoryRepository(
    driver: SqlDriver,
    private val now: () -> Long = ::systemNow,
    private val newId: () -> String = ::randomId,
) {
    private val db = BeforeTheLossDatabase(driver)
    private val q = db.inventoryQueries

    // Rooms -----------------------------------------------------------------

    fun rooms(includeArchived: Boolean = false): List<Room> =
        (if (includeArchived) q.allLiveRooms() else q.activeRooms()).executeAsList().map { it.toRoom() }

    fun room(id: String): Room? = q.roomById(id).executeAsOneOrNull()?.takeIf { it.deleted_at == null }?.toRoom()

    /** Adds a room; a name already in use gets the next number ("Bedroom 2"). */
    fun addRoom(name: String, icon: String? = null): Room {
        require(name.isNotBlank()) { "a room needs a name" }
        val clean = Room.nextAvailableName(name, rooms(includeArchived = true).map { it.name })
        val time = now()
        val id = newId()
        val order = q.maxRoomSortOrder().executeAsOne() + 1
        q.insertRoom(id, clean, icon, null, order, 0L, time, time)
        return room(id)!!
    }

    fun renameRoom(id: String, name: String) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "a room needs a name" }
        q.renameRoom(clean, now(), id)
    }

    fun setArchived(id: String, archived: Boolean) = q.setRoomArchived(if (archived) 1L else 0L, now(), id)

    /** Rooms in the order given; ids not listed keep their relative order after them. */
    fun reorderRooms(orderedIds: List<String>) = db.transaction {
        val time = now()
        orderedIds.forEachIndexed { index, id -> q.setRoomSortOrder(index.toLong(), time, id) }
    }

    fun itemCount(roomId: String): Long = q.countLiveItemsInRoom(roomId).executeAsOne()

    /**
     * Soft-deletes a room (ROADMAP §5 rule 5). If it still holds items, the
     * caller must either name a room to move them to, or pass
     * [deleteItems] = true after asking the user; otherwise this refuses.
     */
    fun deleteRoom(id: String, moveItemsTo: String? = null, deleteItems: Boolean = false) {
        val count = itemCount(id)
        require(count == 0L || moveItemsTo != null || deleteItems) {
            "room holds $count item(s): move them or confirm deleting them"
        }
        require(moveItemsTo != id) { "cannot move items into the room being deleted" }
        if (moveItemsTo != null) requireNotNull(room(moveItemsTo)) { "target room does not exist" }
        db.transaction {
            val time = now()
            when {
                moveItemsTo != null -> q.moveItemsToRoom(toRoom = moveItemsTo, now = time, fromRoom = id)
                deleteItems -> q.softDeleteItemsInRoom(now = time, roomId = id)
            }
            q.softDeleteRoom(time, time, id)
        }
    }

    fun restoreRoom(id: String) = q.restoreRoom(now(), id)

    // Items -----------------------------------------------------------------

    fun items(roomId: String): List<Item> = q.itemsInRoom(roomId).executeAsList().map { load(it) }

    fun allItems(): List<Item> = q.allLiveItems().executeAsList().map { load(it) }

    fun item(id: String): Item? = q.itemById(id).executeAsOneOrNull()?.takeIf { it.deleted_at == null }?.let { load(it) }

    /** Saves a new item. Drafts are fine: required fields never block saving (Appendix B.3). */
    fun addItem(
        roomId: String,
        name: String,
        categoryKey: String = "other",
        values: Map<String, FieldValue> = emptyMap(),
        status: ItemStatus = ItemStatus.DRAFT,
    ): Item {
        requireNotNull(room(roomId)) { "room $roomId does not exist" }
        val time = now()
        val id = newId()
        db.transaction {
            q.insertItem(id, roomId, categoryKey, name.trim().ifEmpty { "Untitled item" }, status.slug(), time, time)
            writeValues(id, values)
        }
        return item(id)!!
    }

    /** Replaces an item's header and values; photos are managed separately. */
    fun updateItem(item: Item) {
        requireNotNull(room(item.roomId)) { "room ${item.roomId} does not exist" }
        db.transaction {
            q.updateItemHeader(item.roomId, item.categoryKey, item.name.trim().ifEmpty { "Untitled item" }, item.status.slug(), now(), item.id)
            q.deleteValuesForItem(item.id)
            writeValues(item.id, item.values)
        }
    }

    fun setStatus(id: String, status: ItemStatus) {
        val current = item(id) ?: return
        updateItem(current.copy(status = status))
    }

    fun moveItem(id: String, toRoomId: String) {
        val current = item(id) ?: return
        updateItem(current.copy(roomId = toRoomId))
    }

    fun deleteItem(id: String) = q.softDeleteItem(now(), now(), id)

    fun restoreItem(id: String) = q.restoreItem(now(), id)

    fun addPhoto(itemId: String, role: PhotoRole, path: String, width: Int, height: Int, capturedAt: Long = now()): ItemPhoto {
        val id = newId()
        q.insertPhoto(id, itemId, role.slug, path, width.toLong(), height.toLong(), capturedAt)
        return ItemPhoto(id, role, path, width, height, capturedAt)
    }

    /**
     * Removes a photo from its item. Returns the photo's path if no other item
     * still uses the same file (photos are content-addressed and can be shared),
     * so the caller can delete the file; null otherwise.
     */
    fun deletePhoto(id: String): String? {
        val path = q.photoById(id).executeAsOneOrNull()?.path ?: return null
        q.deletePhoto(id)
        return path.takeIf { q.countPhotosWithPath(it).executeAsOne() == 0L }
    }

    /**
     * Hard-deletes anything soft-deleted more than [retentionMillis] ago
     * (30 days by default, ROADMAP §5 rule 6). Returns the photo file paths
     * that are no longer referenced, for the caller to delete from storage.
     */
    fun purgeDeleted(retentionMillis: Long = THIRTY_DAYS_MS): List<String> {
        val cutoff = now() - retentionMillis
        return db.transactionWithResult {
            val paths = q.purgePhotoRowsReturningPaths(cutoff).executeAsList()
            q.purgeValues(cutoff)
            q.purgePhotos(cutoff)
            q.purgeItems(cutoff)
            q.purgeRooms(cutoff)
            // A file shared with a live item (same photo, same hash) must stay.
            paths.distinct().filter { q.countPhotosWithPath(it).executeAsOne() == 0L }
        }
    }

    // Catalogue (Appendix B.8: current + one previous, installed atomically) --

    /** The JSON of the newest installed catalogue, or null on a fresh install. */
    fun installedCatalogueJson(): String? = q.installedCatalogues().executeAsList().firstOrNull()?.json

    fun installedCatalogueVersion(): String? = q.installedCatalogues().executeAsList().firstOrNull()?.content_version

    /**
     * Installs [json] if its content version is newer than what is installed,
     * keeping exactly one previous version. Validation is the caller's job
     * (CatalogValidator) and must happen before this. Returns true if installed.
     */
    fun installCatalogueIfNewer(contentVersion: String, schemaVersion: String, json: String): Boolean {
        val current = installedCatalogueVersion()
        if (current != null && compareVersions(contentVersion, current) <= 0) return false
        db.transaction {
            q.insertCatalogue(contentVersion, schemaVersion, json, now())
            q.installedCatalogues().executeAsList().drop(2).forEach { q.deleteCatalogue(it.content_version) }
        }
        return true
    }

    // Mapping ---------------------------------------------------------------

    private fun writeValues(itemId: String, values: Map<String, FieldValue>) {
        values.forEach { (key, value) -> q.upsertValue(itemId, key, value.raw, value.source.slug()) }
    }

    private fun load(row: homeinv.core.db.Item): Item = Item(
        id = row.id,
        roomId = row.room_id,
        categoryKey = row.category_key,
        name = row.name,
        values = q.valuesForItem(row.id).executeAsList().associate { it.field_key to FieldValue(it.value_, sourceOf(it.source)) },
        photos = q.photosForItem(row.id).executeAsList().map {
            ItemPhoto(it.id, PhotoRole.fromSlug(it.role), it.path, it.width.toInt(), it.height.toInt(), it.captured_at)
        },
        status = if (row.status == "confirmed") ItemStatus.CONFIRMED else ItemStatus.DRAFT,
        createdAtEpochMillis = row.created_at,
        updatedAtEpochMillis = row.updated_at,
    )

    private fun homeinv.core.db.Room.toRoom() = Room(
        id = id,
        name = name,
        icon = icon,
        coverPhotoPath = cover_photo_path,
        sortOrder = sort_order.toInt(),
        archived = archived != 0L,
    )

    companion object {
        const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000

        /** Compares dotted numeric versions such as "2026.12.2"; non-numeric parts compare as 0. */
        fun compareVersions(a: String, b: String): Int {
            val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
            val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(pa.size, pb.size)) {
                val c = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return 0
        }
    }
}

private fun ItemStatus.slug() = if (this == ItemStatus.CONFIRMED) "confirmed" else "draft"

private fun ValueSource.slug() = name.lowercase()

private fun sourceOf(slug: String): ValueSource =
    ValueSource.entries.firstOrNull { it.name.equals(slug, ignoreCase = true) } ?: ValueSource.USER

@OptIn(ExperimentalTime::class)
private fun systemNow(): Long = Clock.System.now().toEpochMilliseconds()

@OptIn(ExperimentalUuidApi::class)
private fun randomId(): String = Uuid.random().toString()
