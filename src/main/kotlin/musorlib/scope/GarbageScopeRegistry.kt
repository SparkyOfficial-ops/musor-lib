package musorlib.scope

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages [GarbageScope] lifecycles per player and disposes them automatically on
 * [PlayerQuitEvent], [PlayerChangedWorldEvent], or [disposeAll] (for `onDisable()`).
 */
class GarbageScopeRegistry(
    private val plugin: Plugin,
) : Listener {

    private data class Entry(
        val scope: GarbageScope,
        val disposeOnWorldChange: Boolean,
    )

    private val playerScopes = ConcurrentHashMap<UUID, MutableList<Entry>>()
    private val globalScopes = ConcurrentHashMap.newKeySet<GarbageScope>()

    @Volatile
    private var registered = false

    /**
     * Registers this registry as a Bukkit [Listener] for [plugin]. Safe to call multiple times.
     */
    fun register(): GarbageScopeRegistry {
        if (!registered) {
            registered = true
            Bukkit.getPluginManager().registerEvents(this, plugin)
        }
        return this
    }

    /**
     * Creates a new [GarbageScope] bound to [player].
     *
     * @param replaceExisting if true, disposes any previously active scopes for [player] first.
     * @param disposeOnWorldChange if true, disposes the scope when [player] changes worlds.
     */
    fun createFor(
        player: Player,
        replaceExisting: Boolean = false,
        disposeOnWorldChange: Boolean = true,
    ): GarbageScope {
        if (replaceExisting) {
            disposeFor(player.uniqueId)
        }
        val scope = GarbageScope(plugin.logger)
        val list = playerScopes.computeIfAbsent(player.uniqueId) { mutableListOf() }
        synchronized(list) {
            list.add(Entry(scope, disposeOnWorldChange))
        }
        scope.onDispose {
            synchronized(list) {
                list.removeIf { it.scope === scope }
            }
        }
        return scope
    }

    /**
     * Creates a global (non-player-bound) [GarbageScope] that will be disposed on [disposeAll].
     */
    fun createGlobal(): GarbageScope {
        val scope = GarbageScope(plugin.logger)
        globalScopes.add(scope)
        scope.onDispose { globalScopes.remove(scope) }
        return scope
    }

    /**
     * Disposes all active scopes for [playerId].
     */
    fun disposeFor(playerId: UUID) {
        val entries = playerScopes.remove(playerId) ?: return
        val snapshot = synchronized(entries) { entries.toList() }
        for (entry in snapshot) {
            entry.scope.dispose()
        }
    }

    /**
     * Disposes every active player and global scope. Call this in `JavaPlugin.onDisable()`.
     */
    fun disposeAll() {
        val playerIds = playerScopes.keys.toList()
        for (id in playerIds) {
            disposeFor(id)
        }
        for (scope in globalScopes.toList()) {
            scope.dispose()
        }
        globalScopes.clear()
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        disposeFor(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onWorldChange(event: PlayerChangedWorldEvent) {
        val entries = playerScopes[event.player.uniqueId] ?: return
        val toDispose = synchronized(entries) {
            entries.filter { it.disposeOnWorldChange }.map { it.scope }
        }
        for (scope in toDispose) {
            scope.dispose()
        }
    }
}
