package musorlib.cam

import org.bukkit.Input
import org.bukkit.entity.Player
import kotlin.math.sqrt

/**
 * Normalized 2D top-down movement & action input parsed from Paper's [Player.getCurrentInput].
 */
data class CamInput(
    val dx: Double,
    val dz: Double,
    val jump: Boolean,
    val sneak: Boolean,
    val sprint: Boolean,
) {
    val isMoving: Boolean get() = dx != 0.0 || dz != 0.0

    companion object {
        val ZERO = CamInput(0.0, 0.0, jump = false, sneak = false, sprint = false)

        /**
         * Converts Bukkit/Paper [Input] into a [CamInput] vector.
         *
         * Mapping:
         * - `forward` -> `dz = -1.0` (north / up on screen)
         * - `backward` -> `dz = +1.0` (south / down on screen)
         * - `left` -> `dx = -1.0` (west / left on screen)
         * - `right` -> `dx = +1.0` (east / right on screen)
         */
        fun from(input: Input, normalizeDiagonal: Boolean = true): CamInput {
            var dx = 0.0
            var dz = 0.0
            if (input.isLeft) dx -= 1.0
            if (input.isRight) dx += 1.0
            if (input.isForward) dz -= 1.0
            if (input.isBackward) dz += 1.0

            if (normalizeDiagonal && dx != 0.0 && dz != 0.0) {
                val invLen = 1.0 / sqrt(dx * dx + dz * dz)
                dx *= invLen
                dz *= invLen
            }

            return CamInput(
                dx = dx,
                dz = dz,
                jump = input.isJump,
                sneak = input.isSneak,
                sprint = input.isSprint,
            )
        }
    }
}

/**
 * Reads [Player.getCurrentInput] as a [CamInput].
 */
fun Player.readCamInput(normalizeDiagonal: Boolean = true): CamInput =
    CamInput.from(currentInput, normalizeDiagonal)
