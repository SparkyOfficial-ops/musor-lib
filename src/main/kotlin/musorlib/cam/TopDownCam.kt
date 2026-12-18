package musorlib.cam

import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent
import io.papermc.paper.event.player.PlayerTrackEntityEvent
import musorlib.scope.GarbageScope
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Top-down [ItemDisplay] camera wrapper for minigames and boss fights.
 *
 * - Spawns an [ItemDisplay] camera (avoiding [org.bukkit.entity.LivingEntity]/[org.bukkit.entity.ArmorStand] quirks).
 * - Automatically rebinds `player.spectatorTarget` in [PlayerTrackEntityEvent].
 * - Blocks [PlayerStopSpectatingEntityEvent] while the camera session is active.
 * - Exposes [input] to read `player.currentInput` as a [CamInput].
 * - Cleans up cleanly via [GarbageScope] or [detach].
 */
class TopDownCam private constructor(
    private val plugin: Plugin,
    val player: Player,
    val camera: ItemDisplay,
    private val previousGameMode: GameMode,
    private val previousLocation: Location,
    private val restoreLocationOnDetach: Boolean,
) {
    @Volatile
    var isDetached: Boolean = false
        private set

    /**
     * Moves the camera [ItemDisplay] to [location].
     */
    fun moveTo(location: Location) {
        if (isDetached || !camera.isValid) return
        camera.teleport(location)
    }

    /**
     * Reads [player]'s current input as a [CamInput].
     */
    fun input(normalizeDiagonal: Boolean = true): CamInput =
        player.readCamInput(normalizeDiagonal)

    /**
     * Detaches [player] from the camera, restores previous [GameMode] (and optionally [Location]),
     * and removes the [ItemDisplay]. Idempotent.
     */
    fun detach() {
        if (isDetached) return
        isDetached = true
        listenerFor(plugin).unregister(player.uniqueId, this)

        if (player.isOnline) {
            if (player.spectatorTarget == camera) {
                player.spectatorTarget = null
            }
            if (player.gameMode == GameMode.SPECTATOR && previousGameMode != GameMode.SPECTATOR) {
                player.gameMode = previousGameMode
            }
            if (restoreLocationOnDetach && previousLocation.world != null) {
                player.teleport(previousLocation)
            }
        }
        if (camera.isValid) {
            camera.remove()
        }
    }

    private class CamListener(private val plugin: Plugin) : Listener {
        private val active = ConcurrentHashMap<UUID, TopDownCam>()

        fun register(cam: TopDownCam) {
            active.put(cam.player.uniqueId, cam)?.detach()
        }

        fun unregister(playerId: UUID, cam: TopDownCam) {
            active.remove(playerId, cam)
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        fun onStopSpectating(event: PlayerStopSpectatingEntityEvent) {
            val cam = active[event.player.uniqueId] ?: return
            if (!cam.isDetached && event.spectatorTarget == cam.camera) {
                event.isCancelled = true
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        fun onTrackEntity(event: PlayerTrackEntityEvent) {
            val cam = active[event.player.uniqueId] ?: return
            if (cam.isDetached || event.entity != cam.camera) return
            Bukkit.getScheduler().runTask(plugin, Runnable {
                if (!cam.isDetached && cam.player.isOnline && cam.camera.isValid) {
                    cam.player.spectatorTarget = cam.camera
                }
            })
        }
    }

    companion object {
        private val listeners = WeakHashMap<Plugin, CamListener>()

        private fun listenerFor(plugin: Plugin): CamListener =
            synchronized(listeners) {
                listeners.getOrPut(plugin) {
                    CamListener(plugin).also {
                        Bukkit.getPluginManager().registerEvents(it, plugin)
                    }
                }
            }

        /**
         * Spawns an [ItemDisplay] camera at [location], switches [player] into Spectator mode
         * targeting it, and binds cleanup to [scope] (if provided).
         */
        fun attach(
            plugin: Plugin,
            player: Player,
            location: Location,
            scope: GarbageScope? = null,
            pitch: Float = 90f,
            yaw: Float = 0f,
            teleportDuration: Int = 1,
            restoreLocationOnDetach: Boolean = true,
        ): TopDownCam {
            val world = requireNotNull(location.world) { "Camera location world cannot be null" }
            val camLoc = location.clone().apply {
                this.pitch = pitch
                this.yaw = yaw
            }
            val prevGameMode = player.gameMode
            val prevLocation = player.location.clone()

            val display = world.spawn(camLoc, ItemDisplay::class.java) {
                it.isPersistent = false
                it.teleportDuration = teleportDuration.coerceIn(0, 59)
            }

            val cam = TopDownCam(
                plugin = plugin,
                player = player,
                camera = display,
                previousGameMode = prevGameMode,
                previousLocation = prevLocation,
                restoreLocationOnDetach = restoreLocationOnDetach,
            )

            listenerFor(plugin).register(cam)
            player.gameMode = GameMode.SPECTATOR
            player.spectatorTarget = display
            scope?.onDispose { cam.detach() }
            return cam
        }
    }
}
