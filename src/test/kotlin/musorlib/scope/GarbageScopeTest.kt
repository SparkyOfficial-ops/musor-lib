package musorlib.scope

import musorlib.stub
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.WorldBorder
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.entity.Entity
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.scheduler.BukkitTask
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GarbageScopeTest {

    @Test
    fun `dispose runs cleanups in reverse order and is idempotent`() {
        val log = mutableListOf<Int>()
        val scope = GarbageScope()
        scope.onDispose { log.add(1) }
        scope.onDispose { log.add(2) }
        scope.onDispose { log.add(3) }

        scope.dispose()
        scope.dispose()

        assertTrue(scope.isDisposed)
        assertEquals(listOf(3, 2, 1), log)
    }

    @Test
    fun `dispose isolates exceptions so remaining cleanups still run`() {
        val log = mutableListOf<String>()
        val scope = GarbageScope()
        scope.onDispose { log.add("first") }
        scope.onDispose { error("boom") }
        scope.onDispose { log.add("last") }

        scope.dispose()

        assertEquals(listOf("last", "first"), log)
    }

    @Test
    fun `tracks entity task and block snapshot`() {
        var entityRemoved = false
        val entity = stub<Entity> { method, _ ->
            when (method.name) {
                "isValid" -> true
                "remove" -> {
                    entityRemoved = true
                    Unit
                }
                else -> null
            }
        }

        var taskCancelled = false
        val task = stub<BukkitTask> { method, _ ->
            when (method.name) {
                "isCancelled" -> false
                "cancel" -> {
                    taskCancelled = true
                    Unit
                }
                else -> null
            }
        }

        var stateRestored = false
        var restoredPhysics = true
        val state = stub<BlockState> { method, args ->
            when (method.name) {
                "update" -> {
                    stateRestored = true
                    if (args.size >= 2) {
                        restoredPhysics = args[1] as Boolean
                    }
                    true
                }
                else -> null
            }
        }
        val block = stub<Block> { method, _ ->
            when (method.name) {
                "getState" -> state
                else -> null
            }
        }

        val scope = GarbageScope()
        scope.track(entity)
        scope.track(task)
        scope.snapshotBlock(block)

        scope.dispose()

        assertTrue(entityRemoved)
        assertTrue(taskCancelled)
        assertTrue(stateRestored)
        assertEquals(false, restoredPhysics)
    }

    @Test
    fun `slot allocator allocates within border and frees on scope dispose`() {
        val propKey = NamespacedKey("musorlib", "prop")
        var staleRemovedCount = 0

        val pdc = stub<PersistentDataContainer> { method, args ->
            when (method.name) {
                "has" -> args.firstOrNull() == propKey
                else -> false
            }
        }
        val staleEntity = stub<Entity> { method, _ ->
            when (method.name) {
                "getPersistentDataContainer" -> pdc
                "remove" -> {
                    staleRemovedCount++
                    Unit
                }
                else -> null
            }
        }

        lateinit var worldRef: World
        val border = stub<WorldBorder> { method, _ ->
            when (method.name) {
                "getCenter" -> Location(worldRef, 0.0, 64.0, 0.0)
                "getSize" -> 200.0
                else -> null
            }
        }
        worldRef = stub<World> { method, _ ->
            when (method.name) {
                "getWorldBorder" -> border
                "getMinHeight" -> -64
                "getMaxHeight" -> 320
                "getNearbyEntities" -> listOf(staleEntity)
                else -> null
            }
        }

        val allocator = SlotAllocator(worldRef, slotSize = 64, padding = 16, propKey = propKey)
        assertEquals(4, allocator.capacity())

        val scope = GarbageScope()
        val s0 = allocator.allocate(scope)
        val s1 = allocator.allocate()
        assertNotNull(s0)
        assertNotNull(s1)
        assertEquals(0, s0.index)
        assertEquals(1, s1.index)
        assertEquals(2, allocator.activeCount())

        scope.dispose()
        assertEquals(1, allocator.activeCount())

        val s0Reused = allocator.allocate()
        assertNotNull(s0Reused)
        assertEquals(0, s0Reused.index)

        allocator.allocate()
        allocator.allocate()
        assertNull(allocator.allocate())
        assertTrue(staleRemovedCount > 0)
    }
}
