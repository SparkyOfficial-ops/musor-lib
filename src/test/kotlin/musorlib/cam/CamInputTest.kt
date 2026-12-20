package musorlib.cam

import musorlib.stub
import org.bukkit.Input
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CamInputTest {

    @Test
    fun `maps cardinal and diagonal inputs`() {
        val input = stub<Input> { method, _ ->
            when (method.name) {
                "isForward" -> true
                "isBackward" -> false
                "isLeft" -> false
                "isRight" -> true
                "isJump" -> true
                "isSneak" -> false
                "isSprint" -> true
                else -> false
            }
        }

        val normalized = CamInput.from(input, normalizeDiagonal = true)
        val expected = 1.0 / sqrt(2.0)
        assertEquals(expected, normalized.dx, 1e-6)
        assertEquals(-expected, normalized.dz, 1e-6)
        assertTrue(normalized.jump)
        assertTrue(normalized.sprint)
        assertFalse(normalized.sneak)
        assertTrue(normalized.isMoving)

        val raw = CamInput.from(input, normalizeDiagonal = false)
        assertEquals(1.0, raw.dx, 1e-6)
        assertEquals(-1.0, raw.dz, 1e-6)
    }
}
