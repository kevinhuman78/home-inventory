package homeinv.core.model

/**
 * A room. Items always live in exactly one room, and the capture session
 * inherits the room rather than asking for it per item (Journey A).
 */
data class Room(
    val id: String,
    val name: String,
    val icon: String? = null,
    val coverPhotoPath: String? = null,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
) {
    companion object {
        /** The preset grid offered on first launch; users can add their own names. */
        val PRESETS = listOf(
            "Living Room", "Bedroom", "Kitchen", "Bathroom",
            "Home Office", "Garage", "Storage", "Other",
        )
    }
}
