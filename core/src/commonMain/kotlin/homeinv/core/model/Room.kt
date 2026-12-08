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

        /**
         * Homes have several bedrooms and bathrooms, so a name that is already
         * taken gets the next number: "Bedroom", then "Bedroom 2", "Bedroom 3".
         * Compares case-insensitively and ignores surrounding spaces.
         */
        fun nextAvailableName(wanted: String, existing: Collection<String>): String {
            val typed = wanted.trim()
            val taken = existing.map { it.trim().lowercase() }.toSet()
            if (typed.lowercase() !in taken) return typed
            // Reuse the existing room's spelling, so "bedroom" next to "Bedroom" gives "Bedroom 2".
            val base = existing.first { it.trim().equals(typed, ignoreCase = true) }.trim()
            val numbered = Regex("^" + Regex.escape(base.lowercase()) + " (\\d+)$")
            val highest = taken.mapNotNull { numbered.find(it)?.groupValues?.get(1)?.toIntOrNull() }.maxOrNull() ?: 1
            return "$base ${highest + 1}"
        }
    }
}
