package musorlib.scope

import net.kyori.adventure.audience.Audience
import net.kyori.adventure.bossbar.BossBar as AdventureBossBar
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.boss.BossBar as BukkitBossBar
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.max
import kotlin.math.min

/**
 * Unified session cleanup scope.
 *
 * Registers temporary [Entity], [BlockState] snapshots, [AdventureBossBar] / [BukkitBossBar],
 * [BukkitTask], [InvSnapshot], and arbitrary callbacks, rolling everything back in reverse
 * (LIFO) order when [dispose] is called.
 *
 * [dispose] is idempotent and isolates per-item exceptions so one failure never aborts the rest.
 */
class GarbageScope(
    private val logger: Logger? = null,
) : AutoCloseable {

    private val lock = Any()
    private val cleanups = ArrayList<() -> Unit>()

    @Volatile
    var isDisposed: Boolean = false
        private set

    /**
     * Registers an arbitrary cleanup action to run on [dispose].
     * If this scope is already disposed, [action] runs immediately.
     */
    fun onDispose(action: () -> Unit) {
        val runNow = synchronized(lock) {
            if (isDisposed) {
                true
            } else {
                cleanups.add(action)
                false
            }
        }
        if (runNow) {
            runSafely(action)
        }
    }

    /**
     * Tracks [entity] and removes it on [dispose] if still valid.
     */
    fun <T : Entity> track(entity: T): T {
        onDispose {
            if (entity.isValid) {
                entity.remove()
            }
        }
        return entity
    }

    /**
     * Spawns an entity of type [clazz] at [location], configures it via [init], and tracks it.
     */
    fun <T : Entity> spawn(location: Location, clazz: Class<T>, init: (T) -> Unit = {}): T {
        val world = requireNotNull(location.world) { "Location world cannot be null when spawning ${clazz.simpleName}" }
        val entity = world.spawn(location, clazz) { init(it) }
        return track(entity)
    }

    /**
     * Reified convenience overload for [spawn].
     */
    inline fun <reified T : Entity> spawn(location: Location, noinline init: (T) -> Unit = {}): T =
        spawn(location, T::class.java, init)

    /**
     * Tracks a [BukkitTask] and cancels it on [dispose].
     */
    fun track(task: BukkitTask): BukkitTask {
        onDispose {
            if (!task.isCancelled) {
                task.cancel()
            }
        }
        return task
    }

    /**
     * Tracks a legacy Bukkit [BukkitBossBar] and removes all players on [dispose].
     */
    fun track(bar: BukkitBossBar): BukkitBossBar {
        onDispose {
            bar.removeAll()
        }
        return bar
    }

    /**
     * Shows an Adventure [AdventureBossBar] to [audience] and hides it on [dispose].
     */
    fun showBossBar(audience: Audience, bar: AdventureBossBar): AdventureBossBar {
        audience.showBossBar(bar)
        onDispose {
            audience.hideBossBar(bar)
        }
        return bar
    }

    /**
     * Captures a single [Block]'s state and restores it on [dispose].
     */
    fun snapshotBlock(block: Block, applyPhysics: Boolean = false): BlockState {
        val state = block.state
        onDispose {
            state.update(true, applyPhysics)
        }
        return state
    }

    /**
     * Captures all blocks in the axis-aligned box between ([x1], [y1], [z1]) and ([x2], [y2], [z2])
     * and restores them on [dispose].
     */
    fun snapshotBlocks(
        world: World,
        x1: Int,
        y1: Int,
        z1: Int,
        x2: Int,
        y2: Int,
        z2: Int,
        applyPhysics: Boolean = false,
    ): List<BlockState> {
        val minX = min(x1, x2)
        val maxX = max(x1, x2)
        val minY = max(world.minHeight, min(y1, y2))
        val maxY = min(world.maxHeight - 1, max(y1, y2))
        val minZ = min(z1, z2)
        val maxZ = max(z1, z2)

        val states = ArrayList<BlockState>()
        for (x in minX..maxX) {
            for (y in minY..maxY) {
                for (z in minZ..maxZ) {
                    states.add(world.getBlockAt(x, y, z).state)
                }
            }
        }
        onDispose {
            for (i in states.lastIndex downTo 0) {
                states[i].update(true, applyPhysics)
            }
        }
        return states
    }

    /**
     * Captures all blocks in the box defined by [corner1] and [corner2].
     */
    fun snapshotBlocks(corner1: Location, corner2: Location, applyPhysics: Boolean = false): List<BlockState> {
        val world = requireNotNull(corner1.world) { "corner1.world cannot be null" }
        require(corner2.world == null || corner2.world == world) { "Corners must be in the same world" }
        return snapshotBlocks(
            world = world,
            x1 = corner1.blockX,
            y1 = corner1.blockY,
            z1 = corner1.blockZ,
            x2 = corner2.blockX,
            y2 = corner2.blockY,
            z2 = corner2.blockZ,
            applyPhysics = applyPhysics,
        )
    }

    /**
     * Captures [player]'s inventory (and optionally state) and restores it on [dispose].
     */
    fun snapshotInventory(player: Player, includeState: Boolean = false): InvSnapshot {
        val snapshot = InvSnapshot.capture(player, includeState)
        onDispose {
            snapshot.restore(player)
        }
        return snapshot
    }

    /**
     * Rolls back all registered resources in reverse order. Safe to call multiple times.
     */
    fun dispose() {
        val toRun = synchronized(lock) {
            if (isDisposed) return
            isDisposed = true
            val copy = cleanups.toList()
            cleanups.clear()
            copy
        }
        for (i in toRun.lastIndex downTo 0) {
            runSafely(toRun[i])
        }
    }

    override fun close() {
        dispose()
    }

    private fun runSafely(action: () -> Unit) {
        try {
            action()
        } catch (t: Throwable) {
            if (logger != null) {
                logger.log(Level.WARNING, "Error during GarbageScope.dispose()", t)
            } else {
                t.printStackTrace()
            }
        }
    }
}
