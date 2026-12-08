package homeinv.core.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import homeinv.core.db.BeforeTheLossDatabase
import homeinv.core.model.FieldValue
import homeinv.core.model.InventorySummary
import homeinv.core.model.ItemStatus
import homeinv.core.model.PhotoRole
import homeinv.core.model.ValueSource
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs with `./gradlew :core:jvmTest` against a real SQLite engine. */
class InventoryRepositoryTest {

    private var clock = 1_000_000L
    private var counter = 0
    private val tempFiles = mutableListOf<File>()

    private fun freshRepository(file: File? = null): InventoryRepository {
        val url = if (file == null) JdbcSqliteDriver.IN_MEMORY else "jdbc:sqlite:${file.absolutePath}"
        val driver = JdbcSqliteDriver(url)
        if (file == null || file.length() == 0L) BeforeTheLossDatabase.Schema.create(driver)
        return InventoryRepository(driver, now = { clock }, newId = { "id-${++counter}" })
    }

    @AfterTest
    fun cleanUp() = tempFiles.forEach { it.delete() }

    @Test
    fun `rooms keep their order and archived rooms drop out of the main list`() {
        val repo = freshRepository()
        val living = repo.addRoom("Living Room")
        val kitchen = repo.addRoom("  Kitchen ")
        assertEquals(listOf("Living Room", "Kitchen"), repo.rooms().map { it.name })

        repo.reorderRooms(listOf(kitchen.id, living.id))
        assertEquals(listOf("Kitchen", "Living Room"), repo.rooms().map { it.name })

        repo.setArchived(kitchen.id, true)
        assertEquals(listOf("Living Room"), repo.rooms().map { it.name })
        assertEquals(2, repo.rooms(includeArchived = true).size)
    }

    @Test
    fun `adding a room name that is taken numbers it`() {
        val repo = freshRepository()
        assertEquals("Bedroom", repo.addRoom("Bedroom").name)
        assertEquals("Bedroom 2", repo.addRoom("Bedroom").name)
        assertEquals("Bedroom 3", repo.addRoom("bedroom ").name)
        assertEquals("Kitchen", repo.addRoom("Kitchen").name)
        assertEquals(listOf("Bedroom", "Bedroom 2", "Bedroom 3", "Kitchen"), repo.rooms().map { it.name })
    }

    @Test
    fun `items keep every value with its source`() {
        val repo = freshRepository()
        val room = repo.addRoom("Living Room")
        val tv = repo.addItem(
            roomId = room.id,
            name = "Samsung TV",
            categoryKey = "tv",
            values = mapOf(
                "replacement_value" to FieldValue("50000", ValueSource.ESTIMATE),
                "serial_number" to FieldValue("06LD3CFJ900371V", ValueSource.OCR),
                "brand" to FieldValue("Samsung", ValueSource.USER),
            ),
        )

        val loaded = assertNotNull(repo.item(tv.id))
        assertEquals("tv", loaded.categoryKey)
        assertEquals(ValueSource.OCR, loaded.value("serial_number")?.source)
        assertEquals(ValueSource.ESTIMATE, loaded.value("replacement_value")?.source)
        assertEquals(50000, loaded.replacementValue()?.minorUnits)
        assertEquals(ItemStatus.DRAFT, loaded.status)
    }

    @Test
    fun `updating an item replaces its values and confirming it changes the status`() {
        val repo = freshRepository()
        val room = repo.addRoom("Kitchen")
        val fridge = repo.addItem(room.id, "Fridge", "refrigerator", mapOf("brand" to FieldValue.user("Whirlpol")))

        clock += 1000
        repo.updateItem(fridge.copy(values = mapOf("brand" to FieldValue.user("Whirlpool"))))
        repo.setStatus(fridge.id, ItemStatus.CONFIRMED)

        val loaded = assertNotNull(repo.item(fridge.id))
        assertEquals("Whirlpool", loaded.value("brand")?.raw)
        assertEquals(1, loaded.values.size)
        assertEquals(ItemStatus.CONFIRMED, loaded.status)
        assertTrue(loaded.updatedAtEpochMillis > loaded.createdAtEpochMillis)
    }

    @Test
    fun `totals come from stored items, never from a stored total`() {
        val repo = freshRepository()
        val room = repo.addRoom("Living Room")
        repo.addItem(room.id, "Sofa", "sofa", mapOf("replacement_value" to FieldValue.user("90000")))
        repo.addItem(room.id, "Lamp", "other", mapOf("replacement_value" to FieldValue.user("4550")))

        assertEquals("$945.50", InventorySummary.total(repo.items(room.id)).formatted())
    }

    @Test
    fun `a room with items cannot be deleted without moving or confirming`() {
        val repo = freshRepository()
        val garage = repo.addRoom("Garage")
        val storage = repo.addRoom("Storage")
        val drill = repo.addItem(garage.id, "Drill", "power_tool")

        assertFailsWith<IllegalArgumentException> { repo.deleteRoom(garage.id) }

        repo.deleteRoom(garage.id, moveItemsTo = storage.id)
        assertNull(repo.room(garage.id))
        assertEquals(storage.id, repo.item(drill.id)?.roomId)
    }

    @Test
    fun `deleting is soft for 30 days, then purged with its photo paths`() {
        val repo = freshRepository()
        val room = repo.addRoom("Bedroom")
        val bed = repo.addItem(room.id, "Bed", "bed_frame")
        repo.addPhoto(bed.id, PhotoRole.FRONT, "photos/abc123.jpg", 4000, 3000)

        repo.deleteItem(bed.id)
        assertNull(repo.item(bed.id))
        assertTrue(repo.items(room.id).isEmpty())

        repo.restoreItem(bed.id)
        assertNotNull(repo.item(bed.id))

        repo.deleteItem(bed.id)
        clock += InventoryRepository.THIRTY_DAYS_MS - 1
        assertTrue(repo.purgeDeleted().isEmpty(), "nothing is purged inside 30 days")
        repo.restoreItem(bed.id)
        assertNotNull(repo.item(bed.id), "still restorable on day 29")

        repo.deleteItem(bed.id)
        clock += InventoryRepository.THIRTY_DAYS_MS + 1
        assertEquals(listOf("photos/abc123.jpg"), repo.purgeDeleted())
        repo.restoreItem(bed.id)
        assertNull(repo.item(bed.id), "gone for good after 30 days")
    }

    @Test
    fun `a photo file shared by two items is only released when neither uses it`() {
        val repo = freshRepository()
        val room = repo.addRoom("Office")
        val a = repo.addItem(room.id, "Laptop")
        val b = repo.addItem(room.id, "Laptop bag")
        val pa = repo.addPhoto(a.id, PhotoRole.FRONT, "photos/same.jpg", 10, 10)
        val pb = repo.addPhoto(b.id, PhotoRole.DETAIL, "photos/same.jpg", 10, 10)

        assertNull(repo.deletePhoto(pa.id), "still used by the other item")
        assertEquals("photos/same.jpg", repo.deletePhoto(pb.id))
        assertTrue(repo.item(a.id)!!.photos.isEmpty())
    }

    @Test
    fun `20 items survive closing and reopening the database`() {
        // Phase 1's exit criterion, at the data layer: add 20 items, "kill the
        // app" (drop the driver), reopen from the same file, everything is there.
        val file = File.createTempFile("beforetheloss", ".db").also { it.delete(); tempFiles += it }
        val first = freshRepository(file)
        val room = first.addRoom("Living Room")
        repeat(20) { i ->
            first.addItem(room.id, "Item ${i + 1}", values = mapOf("replacement_value" to FieldValue.user("${(i + 1) * 100}")))
        }

        val reopened = freshRepository(file)
        val items = reopened.items(room.id)
        assertEquals(20, items.size)
        assertEquals("Item 20", items.last().name)
        assertEquals(21000, InventorySummary.total(items).minorUnits)
    }

    @Test
    fun `the catalogue installs only when newer and keeps one previous version`() {
        val repo = freshRepository()
        assertNull(repo.installedCatalogueJson())

        assertTrue(repo.installCatalogueIfNewer("2026.12.1", "1.0.0", "{\"v\":1}"))
        clock += 1
        assertTrue(repo.installCatalogueIfNewer("2026.12.2", "1.0.0", "{\"v\":2}"))
        clock += 1
        assertFalse(repo.installCatalogueIfNewer("2026.12.2", "1.0.0", "{\"v\":2}"), "same version is not reinstalled")
        assertFalse(repo.installCatalogueIfNewer("2026.11.9", "1.0.0", "{\"v\":0}"), "older is ignored")
        assertEquals("{\"v\":2}", repo.installedCatalogueJson())

        clock += 1
        assertTrue(repo.installCatalogueIfNewer("2026.12.10", "1.0.0", "{\"v\":3}"), "12.10 is newer than 12.2")
        assertEquals("2026.12.10", repo.installedCatalogueVersion())
    }
}
