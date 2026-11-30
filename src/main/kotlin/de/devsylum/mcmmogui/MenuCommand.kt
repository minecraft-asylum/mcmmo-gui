package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.McmmoSkills
import de.devsylum.mcmmogui.menu.McmmoExtras
import de.devsylum.mcmmogui.menu.McmmoSource
import de.devsylum.mcmmogui.menu.TreasureKind
import de.devsylum.mcmmogui.menu.Nav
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

/** From the console, `check` runs [SelfCheck]; `update`, from the console or with [UpdateChecker.PERMISSION], stages an update. */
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
        menu.open(player, target(args))
        return true
    }

    /** For anyone else, as for a player named "update", it is a player's name. */
    private fun isUpdate(sender: CommandSender, args: Array<out String>) =
        args.size == 1 && args[0].equals(UpdateChecker.ARGUMENT, ignoreCase = true) && sender.hasPermission(UpdateChecker.PERMISSION)

    /** The keywords, a skill's name and `top` win over a player's name. */
    private fun target(args: Array<out String>): Nav {
        val first = args.firstOrNull() ?: return Nav.Overview
        keyword(first)?.let { return it }
        if (first.equals(TOP, ignoreCase = true)) {
            val skill = args.getOrNull(1)?.let(source::match)?.takeUnless(McmmoSkills::isChild)
            return Nav.Top(skill?.name, Nav.Overview)
        }
        source.match(first)?.let { return Nav.Skill(it.name) }
        return if (args.size == 1) Nav.Player(first, Nav.Overview) else Nav.Overview
    }

    override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
        if (!sender.hasPermission(PERMISSION)) return emptyList()
        val locale = Texts.current.locale
        val boards by lazy { source.tabs().mapNotNull { tab -> tab.skillId?.let { tab.label.lowercase(locale) } } }
        return when (args.size) {
            0, 1 -> {
                val typed = args.firstOrNull()?.lowercase(locale) ?: ""
                val admin = if (sender.hasPermission(UpdateChecker.PERMISSION)) listOf(UpdateChecker.ARGUMENT) else emptyList()
                (listOf(TOP) + KEYWORDS + allNames(locale) + admin).filter { it.startsWith(typed) } +
                    players(sender).filter { it.lowercase(locale).startsWith(typed) }
            }
            2 -> if (args[0].equals(TOP, ignoreCase = true)) boards.filter { it.startsWith(args[1].lowercase(locale)) } else emptyList()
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
        const val TREASURES = "treasures"
        const val SETTINGS = "settings"
        const val BOOSTS = "boosts"
        val KEYWORDS = listOf(TREASURES, SETTINGS, BOOSTS)

        /**
         * English, as `top`; a player named Treasures, Settings or Boosts is then reached with /inspect. « Back goes
         * where it would from the menu: the Fishing page, the overview.
         */
        fun keyword(word: String): Nav? = when (word.lowercase(Locale.ROOT)) {
            TREASURES -> Nav.Treasures(TreasureKind.FISHING, Nav.Skill(TreasureKind.FISHING.skillId))
            SETTINGS -> Nav.Preferences(Nav.Overview)
            BOOSTS -> Nav.Boosts(Nav.Overview)
            else -> null
        }
    }
}
