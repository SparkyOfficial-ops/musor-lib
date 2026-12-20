package musorlib.trash

import musorlib.stub
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrashUtilsTest {

    @Test
    fun `rate window enforces limit and slides over time`() {
        var now = 1000L
        val window = RateWindow<String>(windowMillis = 1000L) { now }

        assertTrue(window.tryAcquire("p1", limit = 3, cost = 2))
        assertEquals(1, window.remaining("p1", limit = 3))
        assertFalse(window.tryAcquire("p1", limit = 3, cost = 2))
        assertTrue(window.tryAcquire("p1", limit = 3, cost = 1))
        assertEquals(3, window.count("p1"))

        now = 2001L
        assertEquals(0, window.count("p1"))
        assertTrue(window.tryAcquire("p1", limit = 3, cost = 3))
    }

    @Test
    fun `scoreboard garbage purges only matching prefix`() {
        val unregistered = mutableListOf<String>()

        fun fakeTeam(name: String): Team = stub { method, _ ->
            when (method.name) {
                "getName" -> name
                "unregister" -> {
                    unregistered.add(name)
                    Unit
                }
                else -> null
            }
        }

        fun fakeObjective(name: String): Objective = stub { method, _ ->
            when (method.name) {
                "getName" -> name
                "unregister" -> {
                    unregistered.add(name)
                    Unit
                }
                else -> null
            }
        }

        val t1 = fakeTeam("oci12_red")
        val t2 = fakeTeam("other_team")
        val o1 = fakeObjective("oci12_hp")
        val o2 = fakeObjective("global_kills")

        val sb = stub<Scoreboard> { method, _ ->
            when (method.name) {
                "getTeams" -> setOf(t1, t2)
                "getObjectives" -> setOf(o1, o2)
                else -> null
            }
        }

        val removed = ScoreboardGarbage.purgeByPrefix(sb, "oci12_")
        assertEquals(2, removed)
        assertEquals(listOf("oci12_red", "oci12_hp"), unregistered)
    }
}
