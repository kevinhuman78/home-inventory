package homeinv.core.photos

/**
 * Where photos live on the device (ROADMAP §5 rule 4).
 *
 * Photos are content-addressed: the file name is the SHA-256 of the bytes, so
 * adding the same photo twice stores it once. Paths handed to the database are
 * relative ("photos/<hash>.jpg"), so a backup restored on another phone, with a
 * different app folder, still points at the right files.
 */
interface PhotoStore {
    /** Stores [bytes] (a JPEG) and returns its relative path. Idempotent. */
    fun save(bytes: ByteArray): String

    /** Relative path of the small display copy that goes with [path]. */
    fun thumbnailPathFor(path: String): String = path.removeSuffix(".jpg") + "_thumb.jpg"

    /** Deletes a photo and its thumbnail. Safe to call for a path that is gone. */
    fun delete(path: String)
}
