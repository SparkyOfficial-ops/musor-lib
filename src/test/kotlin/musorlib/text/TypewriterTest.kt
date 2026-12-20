package musorlib.text

import musorlib.stub
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TypewriterTest {

    private fun stubPlayer(): Player {
        val world = stub<World> { _, _ -> null }
        val loc = Location(world, 0.0, 64.0, 0.0)
        return stub<Player> { method, _ ->
            when (method.name) {
                "getLocation" -> loc
                else -> null
            }
        }
    }

    @Test
    fun `steps through lines with holdTicks and fires onDone once`() {
        val player = stubPlayer()
        val rendered = mutableListOf<String>()
        var doneCount = 0

        val tw = Typewriter(
            lines = listOf("Hi", "Ok"),
            voice = null,
            holdTicks = 1,
            renderer = { _, text -> rendered.add(text) },
        ).onDone { doneCount++ }

        assertTrue(tw.step(player))  // "H"
        assertTrue(tw.step(player))  // "Hi"
        assertTrue(tw.step(player))  // hold "Hi" -> advances to "Ok"
        assertTrue(tw.step(player))  // "O"
        assertTrue(tw.step(player))  // "Ok"
        assertFalse(tw.step(player)) // hold "Ok" -> done!
        assertFalse(tw.step(player)) // extra step is no-op

        assertEquals(listOf("H", "Hi", "Hi", "O", "Ok", "Ok"), rendered)
        assertEquals(1, doneCount)
    }

    @Test
    fun `supports skip, reset, and onLine callbacks`() {
        val player = stubPlayer()
        val startedLines = mutableListOf<Pair<Int, String>>()
        var doneCount = 0

        val tw = Typewriter(
            lines = listOf("AB", "CD"),
            voice = null,
            holdTicks = 0,
            renderer = { _, _ -> },
        )
            .onLine { idx, line -> startedLines.add(idx to line) }
            .onDone { doneCount++ }

        assertTrue(tw.step(player))  // 'A'
        assertTrue(tw.step(player))  // 'B' -> advances to line 1
        assertEquals(listOf(0 to "AB"), startedLines)
        assertEquals(1, tw.lineIndex)

        tw.skip(player)
        assertTrue(tw.isDone)
        assertEquals(1, doneCount)

        tw.reset()
        assertFalse(tw.isDone)
        assertEquals(0, tw.lineIndex)
        assertEquals(0, tw.charIndex)

        tw.skip(player)
        assertEquals(2, doneCount)
    }
}
