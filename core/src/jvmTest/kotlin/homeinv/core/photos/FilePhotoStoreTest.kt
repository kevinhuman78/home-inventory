package homeinv.core.photos

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FilePhotoStoreTest {

    private val root = Files.createTempDirectory("photos").toFile().also { it.deleteOnExit() }
    private val store = FilePhotoStore(root)

    @Test
    fun `the same photo is stored once, under its hash`() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val first = store.save(bytes)
        val second = store.save(bytes.copyOf())
        assertEquals(first, second)
        assertTrue(first.matches(Regex("photos/[0-9a-f]{64}\\.jpg")))
        assertEquals(1, root.resolve("photos").listFiles()!!.size)
        assertNotEquals(first, store.save(byteArrayOf(9)))
    }

    @Test
    fun `deleting removes the photo and its thumbnail`() {
        val path = store.save(byteArrayOf(5, 6, 7))
        val thumb = store.resolve(store.thumbnailPathFor(path)).also { it.writeBytes(byteArrayOf(0)) }
        store.delete(path)
        assertFalse(store.resolve(path).exists())
        assertFalse(thumb.exists())
        store.delete(path) // already gone: no error
    }

    @Test
    fun `paths cannot escape the photo folder`() {
        assertFailsWith<IllegalArgumentException> { store.resolve("../secrets.db") }
        assertFailsWith<IllegalArgumentException> { store.resolve("/etc/passwd") }
    }
}
