package de.devsylum.mcmmogui

import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import com.gmail.nossr50.mcMMO
import com.gmail.nossr50.util.player.UserManager
import de.devsylum.mcmmogui.menu.McmmoExtras
import de.devsylum.mcmmogui.menu.McmmoSkills
import de.devsylum.mcmmogui.menu.McmmoSource
import de.devsylum.mcmmogui.menu.Nodes
import de.devsylum.mcmmogui.menu.SkillMenu
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.plugin.Plugin
import java.util.Locale

/**
 * Opens a screen for mcMMO's player commands ([Redirect] says which). Only what a player types reaches this event:
 * the console, command blocks and other plugins' `performCommand` go straight to mcMMO.
 *
 * HIGHEST, after mcMMO's own listener (LOW), which turns a localized skill command into the English one, so only the
 * English names need matching.
 */
class CommandRedirect(
    private val plugin: Plugin,
    private val menu: SkillMenu,
    private val source: McmmoSource,
    private val extras: McmmoExtras,
) : Listener {

    private val from23 = extras.from23

    private val skills = object : Redirect.Skills {
        // Only the skills the menu shows (McmmoSource.skills): a command mcMMO declares but doesn't run stays its own
        override fun ofCommand(command: String): String? = source.skills()
            .firstOrNull { it.toString().lowercase(Locale.ENGLISH) == command }?.name

        override fun match(name: String): String? = source.match(name)?.name
        override fun isChild(id: String): Boolean = McmmoSkills.isChild(PrimarySkillType.valueOf(id))
        override fun hasGuide(id: String): Boolean = source.guideSections(PrimarySkillType.valueOf(id)).isNotEmpty()
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        val player = event.player
        val hit = Redirect.forMessage(event.message, ::mcmmoCommand, skills, { mayRun(player, it) }, { others(player, it) }, from23) { true } ?: return
        event.isCancelled = true
        val open = Runnable { if (player.isOnline) menu.open(player, hit.nav) }
        if (Bukkit.isPrimaryThread()) open.run() else Bukkit.getScheduler().runTask(plugin, open)
    }

    /** McRankCommand's checks, in its order; null where it would refuse. Vanished players are not refused, as by mcMMO. */
    private fun others(player: Player, name: String): String? {
        if (!player.hasPermission(Nodes.MCRANK_OTHERS)) return null
        val matched = source.matchedName(name)
        if (source.isPlaceholder(matched)) return null
        val target = UserManager.getOfflinePlayer(matched)?.player ?: return matched
        if (!player.hasPermission(Nodes.MCRANK_FAR) && !source.isNear(player, target)) return null
        return target.name
    }

    private fun mcmmoCommand(label: String): String? {
        // The command map resolves aliases and namespaced labels
        val command = Bukkit.getPluginCommand(label) ?: return null
        if (command.plugin !== mcMMO.p) return null
        return command.name.lowercase(Locale.ENGLISH)
    }

    /**
     * `/xprate` opens Boosts only for players who may see the rates (`/xprate show`); `/mmoxpbar` opens Your settings
     * only where its XP-bar switch is shown (Experience_Bars on, the bars' state readable), else mcMMO answers it.
     */
    private fun mayRun(player: Player, name: String): Boolean = source.mayRun(player, name) && when (name) {
        Redirect.XPRATE -> player.hasPermission(Nodes.XPRATE_SHOW)
        Redirect.MMOXPBAR -> source.profile(player)?.let { extras.switches(player, it).xpBars != null } == true
        else -> true
    }
}
