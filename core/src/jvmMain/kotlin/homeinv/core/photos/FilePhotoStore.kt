package homeinv.core.photos

import java.io.File
import java.security.MessageDigest

/**
 * [PhotoStore] on a plain directory. Used by Android (which consumes core's JVM
 * build) and by the JVM tests. iOS needs its own, on NSFileManager.
 */
class FilePhotoStore(private val root: File) : PhotoStore {

    override fun save(bytes: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val path = "$DIR/$hash.jpg"
        val file = resolve(path)
        if (!file.exists()) {
            file.parentFile?.mkdirs()
            // Write to a temporary name first so a crash never leaves a half-written photo.
            val partial = File(file.parentFile, "$hash.jpg.part")
            partial.writeBytes(bytes)
            if (!partial.renameTo(file)) {
                partial.delete()
                if (!file.exists()) error("could not store photo $path")
            }
        }
        return path
    }

    override fun delete(path: String) {
        resolve(path).delete()
        resolve(thumbnailPathFor(path)).delete()
    }

    /** The real file behind a relative path. Refuses paths that escape the root. */
    fun resolve(path: String): File {
        require(!path.contains("..") && !path.startsWith("/")) { "photo path must be relative: $path" }
        return File(root, path)
    }

    companion object {
        const val DIR = "photos"
    }
}
