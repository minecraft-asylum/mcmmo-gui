package de.devsylum.mcmmogui.menu

/**
 * Whether a viewer may see another player, as mcMMO 2.3.002's `/inspect <name>` (InspectCommand) decides it, refusals
 * included: one decision for the whole view. Pure; McmmoSource gathers the [Facts].
 *
 * On mcMMO 2.2 too: its own /inspect shows offline and vanished players without `mcmmo.commands.inspect.far`, which
 * the menu keeps asking for.
 */
object Peek {

    enum class Refusal { NO_PERMISSION, DOES_NOT_EXIST, OFFLINE, TOO_FAR }

    data class Facts(
        // /inspect's permission is a list, any one node of which is enough
        val inspect: Boolean,
        val inspectFar: Boolean,
        val inspectHidden: Boolean,
        val placeholder: Boolean,
        // Online with data loaded
        val online: Boolean,
        // Irrelevant when offline
        val seen: Boolean = true,
        // Irrelevant when offline; another world is too far
        val near: Boolean = false,
    )

    sealed interface Decision {
        /**
         * [live] false: read from the database. /inspect heads a hidden player as offline; the menu's title is the same
         * for everyone, so it gives nothing away either.
         */
        data class Shown(val live: Boolean) : Decision

        data class Refused(val why: Refusal) : Decision
    }

    /** InspectCommand.onCommand, in its order. */
    fun decide(f: Facts): Decision = when {
        !f.inspect -> Decision.Refused(Refusal.NO_PERMISSION)
        f.placeholder -> Decision.Refused(Refusal.DOES_NOT_EXIST)
        !f.online -> if (f.inspectFar) Decision.Shown(live = false) else Decision.Refused(Refusal.OFFLINE)
        else -> {
            // CommandUtils.hidden: treated as offline
            val hidden = !f.seen && !f.inspectHidden
            when {
                hidden && !f.inspectFar -> Decision.Refused(Refusal.OFFLINE)
                !hidden && !f.near && !f.inspectFar -> Decision.Refused(Refusal.TOO_FAR)
                else -> Decision.Shown(live = true)
            }
        }
    }
}
