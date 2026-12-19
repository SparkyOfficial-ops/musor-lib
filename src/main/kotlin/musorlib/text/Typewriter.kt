package musorlib.text

import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import org.bukkit.Sound
import org.bukkit.entity.Player
import java.time.Duration

/**
 * Character-by-character dialogue / title state machine.
 *
 * Example:
 * ```kotlin
 * val tw = Typewriter(lines, voice = Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO)
 *     .onDone { /* next phase */ }
 * // inside a repeating tick task:
 * if (!tw.step(player)) task.cancel()
 * ```
 */
class Typewriter(
    private val lines: List<String>,
    private val voice: Sound? = Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO,
    private val voiceVolume: Float = 0.6f,
    private val voicePitch: Float = 1.0f,
    private val charsPerStep: Int = 1,
    private val holdTicks: Int = 20,
    private val skipSpacesForVoice: Boolean = true,
    private val renderer: (Player, String) -> Unit = ACTION_BAR,
) {
    constructor(
        vararg lines: String,
        voice: Sound? = Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO,
        voiceVolume: Float = 0.6f,
        voicePitch: Float = 1.0f,
        charsPerStep: Int = 1,
        holdTicks: Int = 20,
        skipSpacesForVoice: Boolean = true,
        renderer: (Player, String) -> Unit = ACTION_BAR,
    ) : this(
        lines = lines.toList(),
        voice = voice,
        voiceVolume = voiceVolume,
        voicePitch = voicePitch,
        charsPerStep = charsPerStep,
        holdTicks = holdTicks,
        skipSpacesForVoice = skipSpacesForVoice,
        renderer = renderer,
    )

    init {
        require(charsPerStep > 0) { "charsPerStep must be positive" }
        require(holdTicks >= 0) { "holdTicks must be non-negative" }
    }

    var lineIndex: Int = 0
        private set
    var charIndex: Int = 0
        private set
    var holdCounter: Int = 0
        private set
    var isDone: Boolean = false
        private set

    private var doneFired = false
    private var onDoneCallback: (() -> Unit)? = null
    private var onLineCallback: ((Int, String) -> Unit)? = null

    /**
     * Currently revealed substring of the active line, or `""` if [lines] is empty or finished.
     */
    val currentText: String
        get() {
            if (lines.isEmpty() || lineIndex >= lines.size) return ""
            val line = lines[lineIndex]
            return line.substring(0, charIndex.coerceIn(0, line.length))
        }

    /**
     * Registers a callback invoked once when all lines and their [holdTicks] complete.
     */
    fun onDone(callback: () -> Unit): Typewriter {
        onDoneCallback = callback
        return this
    }

    /**
     * Registers a callback invoked whenever a new line begins revealing.
     */
    fun onLine(callback: (index: Int, fullLine: String) -> Unit): Typewriter {
        onLineCallback = callback
        return this
    }

    /**
     * Advances the state machine by one tick for [player].
     *
     * @return `true` while dialogue is still running, `false` once finished.
     */
    fun step(player: Player): Boolean {
        if (isDone) return false
        if (lines.isEmpty()) {
            finish()
            return false
        }

        val currentLine = lines[lineIndex]
        if (charIndex == 0 && holdCounter == 0) {
            onLineCallback?.invoke(lineIndex, currentLine)
        }

        if (charIndex < currentLine.length) {
            val prevIndex = charIndex
            charIndex = (charIndex + charsPerStep).coerceAtMost(currentLine.length)
            val newlyRevealed = currentLine.substring(prevIndex, charIndex)

            renderer(player, currentLine.substring(0, charIndex))

            if (voice != null && (!skipSpacesForVoice || newlyRevealed.any { !it.isWhitespace() })) {
                player.playSound(player.location, voice, voiceVolume, voicePitch)
            }

            if (charIndex >= currentLine.length && holdTicks == 0) {
                advanceLine()
            }
            return !isDone
        }

        // Line fully revealed: hold for holdTicks before advancing
        renderer(player, currentLine)
        holdCounter++
        if (holdCounter >= holdTicks) {
            advanceLine()
        }
        return !isDone
    }

    /**
     * Immediately completes the typewriter and fires [onDone] if not yet fired.
     */
    fun skip(player: Player? = null) {
        if (isDone) return
        if (player != null && lines.isNotEmpty()) {
            renderer(player, lines.last())
        }
        lineIndex = lines.size
        charIndex = 0
        holdCounter = 0
        finish()
    }

    /**
     * Resets the state machine back to the first line.
     */
    fun reset() {
        lineIndex = 0
        charIndex = 0
        holdCounter = 0
        isDone = false
        doneFired = false
    }

    private fun advanceLine() {
        lineIndex++
        charIndex = 0
        holdCounter = 0
        if (lineIndex >= lines.size) {
            finish()
        }
    }

    private fun finish() {
        isDone = true
        if (!doneFired) {
            doneFired = true
            onDoneCallback?.invoke()
        }
    }

    companion object {
        val ACTION_BAR: (Player, String) -> Unit = { player, text ->
            player.sendActionBar(Component.text(text))
        }

        val SUBTITLE: (Player, String) -> Unit = { player, text ->
            player.showTitle(
                Title.title(
                    Component.empty(),
                    Component.text(text),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(750), Duration.ofMillis(150)),
                ),
            )
        }
    }
}
