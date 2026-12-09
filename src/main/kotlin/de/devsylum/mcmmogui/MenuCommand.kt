package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.McmmoSkills
import de.devsylum.mcmmogui.menu.McmmoExtras
import de.devsylum.mcmmogui.menu.McmmoSource
import de.devsylum.mcmmogui.menu.Nav
import de.devsylum.mcmmogui.menu.PartyNav
import de.devsylum.mcmmogui.menu.SkillMenu
import de.devsylum.mcmmogui.platform.Platform
import de.devsylum.mcmmogui.text.Texts
import de.devsylum.mcmmogui.update.UpdateChecker
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import java.util.Locale

/**
 * From the console, `check` runs [SelfCheck]; `update`, from the console or with [UpdateChecker.PERMISSION], stages an
 * update; `party` opens the party screens where they are on.
 */
class MenuCommand(
    private val menu: SkillMenu,
    private val source: McmmoSource,
    private val extras: McmmoExtras,
    private val platform: Platform,
    private val updates: UpdateChecker,
) : CommandExecutor, TabCompleter {

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        if (isUpdate(sender, args)) {
            updates.stageNow(sender.name) { platform.send(sender, text(it)) }
            return true
        }
        val player = sender as? Player ?: run {
            if (args.singleOrNull().equals(SelfCheck.ARGUMENT, ignoreCase = true)) {
                SelfCheck(source, extras, platform).run { platform.send(sender, text(it)) }
            } else {
                platform.send(sender, text(source.noConsole(), NamedTextColor.RED))
            }
            return true
        }
        val party = menu.party?.available(player) == true
        when (val route = route(args.toList(), { source.match(it)?.name }, { source.match(it)?.takeUnless(McmmoSkills::isChild)?.name }, party)) {
            is Route.Open -> menu.open(player, route.nav)
            Route.NotASkill -> platform.send(player, text(source.invalidSkill(), NamedTextColor.RED))
            Route.NoPlayer -> platform.send(player, source.usage("$label $INSPECT", source.playerWord()))
        }
        return true
    }

    /** For anyone else, as for a player named "update", it is a player's name. */
    private fun isUpdate(sender: CommandSender, args: Array<out String>) =
        args.size == 1 && args[0].equals(UpdateChecker.ARGUMENT, ignoreCase = true) && sender.hasPermission(UpdateChecker.PERMISSION)

    override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
        if (!sender.hasPermission(PERMISSION)) return emptyList()
        val locale = Texts.current.locale
        val boards by lazy { source.tabs().mapNotNull { tab -> tab.skillId?.let { tab.label.lowercase(locale) } } }
        return when (args.size) {
            0, 1 -> {
                val typed = args.firstOrNull()?.lowercase(locale) ?: ""
                val admin = if (sender.hasPermission(UpdateChecker.PERMISSION)) listOf(UpdateChecker.ARGUMENT) else emptyList()
                val party = if (sender is Player && menu.party?.available(sender) == true) listOf(PARTY) else emptyList()
                (listOf(TOP, INSPECT) + KEYWORDS + party + allNames(locale) + admin).filter { it.startsWith(typed) }
            }
            2 -> when {
                args[0].equals(TOP, ignoreCase = true) -> boards.filter { it.startsWith(args[1].lowercase(locale)) }
                args[0].equals(INSPECT, ignoreCase = true) -> players(sender).filter { it.lowercase(locale).startsWith(args[1].lowercase(locale)) }
                else -> emptyList()
            }
            else -> emptyList()
        }
    }

    private fun players(sender: CommandSender): List<String> {
        val viewer = sender as? Player ?: return emptyList()
        return Bukkit.getOnlinePlayers().filter { it != viewer && viewer.canSee(it) }.map { it.name }
    }

    private fun allNames(locale: Locale): List<String> = source.skills().map { source.name(it).lowercase(locale) }

    companion object {
        /** plugin.yml's command; build.gradle.kts declares it with the same name. */
        const val NAME = "skills"
        const val PERMISSION = "mcmmo-gui.command"
        private const val TOP = "top"
        const val INSPECT = "inspect"
        const val SETTINGS = "settings"
        const val PARTY = "party"
        val KEYWORDS = listOf(SETTINGS)

        /**
         * English, as `top`. « Back goes where it would from the menu: the overview.
         */
        fun keyword(word: String): Nav? = when (word.lowercase(Locale.ROOT)) {
            SETTINGS -> Nav.Preferences(Nav.Overview)
            else -> null
        }

        /**
         * What `/skills` with [args] opens: nothing, the overview; a keyword; `party` where [party] says the party
         * screens are on for the player; `top` with an optional skill; `inspect` with a player's name; a skill's name.
         * [skill] and [board] turn a typed name into mcMMO's skill name, [board] only for skills that have a
         * leaderboard. Anything else is no skill, and `inspect` alone names no player.
         */
        fun route(args: List<String>, skill: (String) -> String?, board: (String) -> String?, party: Boolean = false): Route {
            val first = args.firstOrNull() ?: return Route.Open(Nav.Overview)
            keyword(first)?.let { return Route.Open(it) }
            if (party && first.equals(PARTY, ignoreCase = true)) return Route.Open(PartyNav.Home())
            if (first.equals(TOP, ignoreCase = true)) return Route.Open(Nav.Top(args.getOrNull(1)?.let(board), Nav.Overview))
            if (first.equals(INSPECT, ignoreCase = true)) return args.getOrNull(1)?.let { Route.Open(Nav.Player(it, Nav.Overview)) } ?: Route.NoPlayer
            return skill(first)?.let { Route.Open(Nav.Skill(it)) } ?: Route.NotASkill
        }
    }

    sealed interface Route {
        data class Open(val nav: Nav) : Route
        data object NotASkill : Route
        data object NoPlayer : Route
    }
}
