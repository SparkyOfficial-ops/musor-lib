package musorlib.scope

import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.World
import kotlin.math.floor

/**
 * Allocates non-overlapping coordinate slots inside a [World]'s [org.bukkit.WorldBorder],
 * replacing duplicated `roomSlots` / `arenaSlots` / `slots` logic.
 *
 * Optionally cleans up leftover entities tagged with [propKey] in the slot's bounding box
 * before allocation and upon release.
 */
class SlotAllocator(
    val world: World,
    val slotSize: Int = 64,
    val padding: Int = 16,
    val y: Double = 64.0,
    val propKey: NamespacedKey? = null,
) {
    init {
        require(slotSize > 0) { "slotSize must be positive" }
        require(padding >= 0) { "padding must be non-negative" }
    }

    /**
     * Represents an allocated coordinate slot inside [world].
     */
    data class Slot(
        val index: Int,
        val center: Location,
        val minX: Int,
        val maxX: Int,
        val minZ: Int,
        val maxZ: Int,
    )

    private val lock = Any()
    private val allocated = HashSet<Int>()

    /**
     * Computes the maximum number of slots that currently fit inside [world]'s worldBorder.
     */
    fun capacity(): Int {
        val cols = columnsPerSide()
        return cols * cols
    }

    /**
     * Allocates the lowest available slot inside [world]'s worldBorder, or returns `null` if full.
     *
     * If [scope] is provided, the slot is automatically freed when [scope] is disposed.
     * Any leftover entities tagged with [propKey] inside the slot are removed before returning.
     */
    fun allocate(scope: GarbageScope? = null): Slot? {
        val slot = synchronized(lock) {
            val cap = capacity()
            var chosen = -1
            for (i in 0 until cap) {
                if (i !in allocated) {
                    chosen = i
                    break
                }
            }
            if (chosen < 0) return null
            allocated.add(chosen)
            computeSlot(chosen)
        }
        cleanupProps(slot)
        scope?.onDispose { free(slot) }
        return slot
    }

    /**
     * Frees [slot] and cleans up any leftover [propKey] entities inside it.
     */
    fun free(slot: Slot) {
        cleanupProps(slot)
        synchronized(lock) {
            allocated.remove(slot.index)
        }
    }

    /**
     * Removes any entities within [slot]'s horizontal bounds that carry [propKey] in their PDC.
     */
    fun cleanupProps(slot: Slot) {
        val key = propKey ?: return
        val half = slotSize / 2.0 + 2.0
        val verticalHalf = (world.maxHeight - world.minHeight) / 2.0
        val searchCenter = slot.center.clone().apply {
            y = world.minHeight + verticalHalf
        }
        for (entity in world.getNearbyEntities(searchCenter, half, verticalHalf, half)) {
            if (entity.persistentDataContainer.has(key)) {
                entity.remove()
            }
        }
    }

    /**
     * Returns the number of currently allocated slots.
     */
    fun activeCount(): Int = synchronized(lock) { allocated.size }

    private fun columnsPerSide(): Int {
        val borderSize = world.worldBorder.size
        val usable = borderSize - padding * 2.0
        val step = (slotSize + padding).toDouble()
        if (usable < slotSize) return 0
        return floor((usable + padding) / step).toInt().coerceAtLeast(0)
    }

    private fun computeSlot(index: Int): Slot {
        val cols = columnsPerSide().coerceAtLeast(1)
        val step = (slotSize + padding).toDouble()
        val totalSpan = cols * slotSize + (cols - 1) * padding
        val borderCenter = world.worldBorder.center
        val startX = borderCenter.x - totalSpan / 2.0 + slotSize / 2.0
        val startZ = borderCenter.z - totalSpan / 2.0 + slotSize / 2.0

        val col = index % cols
        val row = index / cols

        val cx = startX + col * step
        val cz = startZ + row * step
        val half = slotSize / 2

        return Slot(
            index = index,
            center = Location(world, cx, y, cz),
            minX = floor(cx).toInt() - half,
            maxX = floor(cx).toInt() + half,
            minZ = floor(cz).toInt() - half,
            maxZ = floor(cz).toInt() + half,
        )
    }
}
