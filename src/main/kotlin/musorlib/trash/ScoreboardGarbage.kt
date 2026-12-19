package musorlib.trash

import musorlib.scope.GarbageScope
import net.kyori.adventure.text.Component
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

/**
 * Tracks temporary [Team] and [Objective] instances and provides prefix-based cleanup
 * (e.g., cleaning up `oci${plot}_*` teams/objectives).
 */
class ScoreboardGarbage : AutoCloseable {
    private val teams = ArrayList<Team>()
    private val objectives = ArrayList<Objective>()

    /**
     * Registers or replaces a temporary [Team] on [scoreboard] and tracks it for cleanup.
     */
    fun createTeam(
        scoreboard: Scoreboard,
        name: String,
        scope: GarbageScope? = null,
    ): Team {
        scoreboard.getTeam(name)?.unregister()
        val team = scoreboard.registerNewTeam(name)
        track(team, scope)
        return team
    }

    /**
     * Registers or replaces a temporary [Objective] on [scoreboard] and tracks it for cleanup.
     */
    fun createObjective(
        scoreboard: Scoreboard,
        name: String,
        criteria: Criteria = Criteria.DUMMY,
        displayName: Component? = null,
        scope: GarbageScope? = null,
    ): Objective {
        scoreboard.getObjective(name)?.unregister()
        val objective = scoreboard.registerNewObjective(name, criteria, displayName)
        track(objective, scope)
        return objective
    }

    fun track(team: Team, scope: GarbageScope? = null): Team {
        teams.add(team)
        scope?.onDispose { safeUnregister(team) }
        return team
    }

    fun track(objective: Objective, scope: GarbageScope? = null): Objective {
        objectives.add(objective)
        scope?.onDispose { safeUnregister(objective) }
        return objective
    }

    /**
     * Unregisters all tracked teams and objectives.
     */
    fun dispose() {
        for (i in teams.lastIndex downTo 0) {
            safeUnregister(teams[i])
        }
        teams.clear()

        for (i in objectives.lastIndex downTo 0) {
            safeUnregister(objectives[i])
        }
        objectives.clear()
    }

    override fun close() {
        dispose()
    }

    companion object {
        /**
         * Unregisters every [Team] and [Objective] in [scoreboard] whose name starts with [prefix].
         *
         * @return total number of unregistered teams and objectives.
         */
        fun purgeByPrefix(scoreboard: Scoreboard, prefix: String): Int {
            require(prefix.isNotEmpty()) { "prefix must not be empty" }
            var removed = 0
            for (team in scoreboard.teams.toList()) {
                if (team.name.startsWith(prefix)) {
                    safeUnregister(team)
                    removed++
                }
            }
            for (objective in scoreboard.objectives.toList()) {
                if (objective.name.startsWith(prefix)) {
                    safeUnregister(objective)
                    removed++
                }
            }
            return removed
        }

        private fun safeUnregister(team: Team) {
            try {
                team.unregister()
            } catch (_: IllegalStateException) {
                // Already unregistered
            }
        }

        private fun safeUnregister(objective: Objective) {
            try {
                objective.unregister()
            } catch (_: IllegalStateException) {
                // Already unregistered
            }
        }
    }
}
