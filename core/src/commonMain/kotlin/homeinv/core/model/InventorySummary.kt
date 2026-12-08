package homeinv.core.model

/**
 * Room and home totals (Journey D).
 *
 * Totals are always computed, never stored — a stored total is stale within a
 * day. Items flagged `came_with_home` are listed but excluded from the total by
 * default, because they are usually the landlord's or the fixtures' problem.
 */
object InventorySummary {

    fun total(items: List<Item>): Money =
        items.asSequence()
            .filterNot { it.cameWithHome() }
            .mapNotNull { it.replacementValue() }
            .fold(Money.ZERO) { running, value -> running + value }

    fun totalsByRoom(items: List<Item>): Map<String, Money> =
        items.groupBy { it.roomId }.mapValues { (_, roomItems) -> total(roomItems) }

    fun excluded(items: List<Item>): List<Item> = items.filter { it.cameWithHome() }

    /** Items still waiting on the user, i.e. the "needs review" list. */
    fun needsReview(items: List<Item>): List<Item> = items.filter { it.status == ItemStatus.DRAFT }
}
