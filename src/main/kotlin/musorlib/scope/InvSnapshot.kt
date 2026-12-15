package musorlib.scope

import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/**
 * Snapshot of a [Player]'s inventory (and optionally movement/gamemode state)
 * that can be restored when a scene or minigame ends.
 */
class InvSnapshot private constructor(
    private val contents: Array<ItemStack?>,
    private val armorContents: Array<ItemStack?>,
    private val extraContents: Array<ItemStack?>,
    private val heldItemSlot: Int,
    private val gameMode: GameMode?,
    private val location: Location?,
    private val allowFlight: Boolean?,
    private val isFlying: Boolean?,
    private val level: Int?,
    private val exp: Float?,
) {
    /**
     * Restores the captured inventory (and optional state) back onto [player].
     */
    fun restore(player: Player) {
        val inv = player.inventory
        inv.contents = contents.map { it?.clone() }.toTypedArray()
        inv.armorContents = armorContents.map { it?.clone() }.toTypedArray()
        inv.extraContents = extraContents.map { it?.clone() }.toTypedArray()
        inv.heldItemSlot = heldItemSlot.coerceIn(0, 8)
        player.updateInventory()

        gameMode?.let { player.gameMode = it }
        allowFlight?.let { player.allowFlight = it }
        isFlying?.let {
            if (player.allowFlight || !it) {
                player.isFlying = it
            }
        }
        level?.let { player.level = it }
        exp?.let { player.exp = it }
        location?.let { loc ->
            if (loc.world != null) {
                player.teleport(loc)
            }
        }
    }

    companion object {
        /**
         * Captures defensive clones of [player]'s inventory.
         *
         * @param includeState when true, also captures [GameMode], [Location], flight flags, and XP.
         */
        fun capture(player: Player, includeState: Boolean = false): InvSnapshot {
            val inv = player.inventory
            return InvSnapshot(
                contents = inv.contents.map { it?.clone() }.toTypedArray(),
                armorContents = inv.armorContents.map { it?.clone() }.toTypedArray(),
                extraContents = inv.extraContents.map { it?.clone() }.toTypedArray(),
                heldItemSlot = inv.heldItemSlot,
                gameMode = if (includeState) player.gameMode else null,
                location = if (includeState) player.location.clone() else null,
                allowFlight = if (includeState) player.allowFlight else null,
                isFlying = if (includeState) player.isFlying else null,
                level = if (includeState) player.level else null,
                exp = if (includeState) player.exp else null,
            )
        }
    }
}
