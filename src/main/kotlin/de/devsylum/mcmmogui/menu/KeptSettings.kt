package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.datatypes.player.McMMOPlayer
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

/** The switches on Settings that are kept across logins, by their key in the player's data. */
enum class Setting(val key: String) {
    ABILITIES("super-abilities"),
    NOTIFICATIONS("skill-messages"),
    SOUND("level-up-sound"),
    XP_BARS("xp-bars"),
    ;

    /** Its state in [switches]; null where Settings hides it. */
    fun of(switches: Switches): Boolean? = when (this) {
        ABILITIES -> switches.abilities
        NOTIFICATIONS -> switches.notifications
        SOUND -> switches.sound
        XP_BARS -> switches.xpBars
    }
}

/**
 * mcMMO forgets its four personal switches at logout; this keeps them, in the player's own data (PersistentDataContainer,
 * on this server only), and puts them back quietly once mcMMO has the player loaded.
 *
 * What is stored is mcMMO's state read back, not the clicks: after a switch in the menu, and at quit (or shutdown), so
 * that the typed commands (/mcability, /mcnotify, /mclevelupsound, /mmoxpbar) count as well. Reading it back at quit is
 * the one point every path passes; the commands themselves can't be watched reliably (console, other plugins'
 * performCommand, aliases), and a crash loses only what was typed since the player's last switch in the menu. A switch Settings hides (no permission,
 * off on the server, older mcMMO) is neither stored nor restored, and its stored value is kept for when it shows again.
 *
 * mcMMO's McMMOPlayerProfileLoadEvent can't be the trigger: it fires on the loading thread before the McMMOPlayer is
 * tracked (PlayerProfileLoadingTask schedules ApplySuccessfulProfile, then calls the event), so UserManager has no
 * player yet. The join waits for the McMMOPlayer instead. Main thread.
 */
class KeptSettings(private val plugin: Plugin, private val source: McmmoSource, private val extras: McmmoExtras) : Listener {

    private val keys = Setting.entries.associateWith { NamespacedKey(plugin, it.key) }

    // Joined, waiting for mcMMO's profile
    private val pending = HashMap<UUID, BukkitTask>()
    // Restored, or switched in the menu: what mcMMO has for them is their choice, not its defaults, and is stored
    private val ready = HashSet<UUID>()
    // Logged once each
    private val failed = HashSet<Setting>()

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        pending.remove(player.uniqueId)?.cancel()
        ready.remove(player.uniqueId)
        var waited = 0L
        lateinit var task: BukkitTask
        task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            waited += POLL_TICKS
            if (!player.isOnline || pending[player.uniqueId] !== task) return@Runnable task.cancel()
            val mmo = source.profile(player)
            if (mmo == null) {
                if (waited >= GIVE_UP_TICKS) {
                    pending.remove(player.uniqueId)
                    task.cancel()
                }
                return@Runnable
            }
            pending.remove(player.uniqueId)
            task.cancel()
            restore(player, mmo)
        }, 1L, POLL_TICKS)
        pending[player.uniqueId] = task
    }

    private fun restore(player: Player, mmo: McMMOPlayer) {
        ready += player.uniqueId
        val wanted = toRestore(read(player), extras.switches(player, mmo))
        for ((setting, on) in wanted) {
            if (!extras.set(mmo, setting, on) && failed.add(setting)) {
                plugin.logger.warning("Could not restore the ${setting.key} switch (${player.name}); it stays as mcMMO starts it")
            }
        }
    }

    /** A switch in the menu: the player's choice, stored now. One made before the restore ran wins over it. */
    fun chosen(player: Player) {
        pending.remove(player.uniqueId)?.cancel()
        ready += player.uniqueId
        save(player)
    }

    /** Before mcMMO's own quit listener (MONITOR), which drops the McMMOPlayer; player data is saved after the event. */
    @EventHandler(priority = EventPriority.LOW)
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        pending.remove(player.uniqueId)?.cancel()
        save(player)
        ready.remove(player.uniqueId)
    }

    /**
     * On shutdown: the server disables plugins before it logs players out, so the quit above never comes. mcMMO,
     * which this plugin depends on, is disabled after it and still has the players; their data is saved afterwards.
     */
    fun saveAll() {
        for (player in plugin.server.onlinePlayers) save(player)
    }

    private fun save(player: Player) {
        // Not restored (mcMMO hadn't loaded them, or the plugin started while they were online): what mcMMO has
        // may be its defaults, not their choice
        if (player.uniqueId !in ready) return
        val mmo = source.profile(player) ?: return
        val data = player.persistentDataContainer
        for ((setting, on) in toStore(read(player), extras.switches(player, mmo))) data.set(keys.getValue(setting), PersistentDataType.BOOLEAN, on)
    }

    private fun read(player: Player): Map<Setting, Boolean> {
        val data = player.persistentDataContainer
        return Setting.entries.mapNotNull { setting -> data.get(keys.getValue(setting), PersistentDataType.BOOLEAN)?.let { setting to it } }.toMap()
    }

    companion object {
        private const val POLL_TICKS = 5L

        /** mcMMO tries three times, a few seconds apart, before it gives up on a profile. */
        private const val GIVE_UP_TICKS = 2 * 60 * 20L

        /** What to put back: each switch Settings shows whose stored state differs from mcMMO's. */
        fun toRestore(stored: Map<Setting, Boolean>, now: Switches): Map<Setting, Boolean> = Setting.entries.mapNotNull { setting ->
            val want = stored[setting] ?: return@mapNotNull null
            val has = setting.of(now) ?: return@mapNotNull null
            if (want != has) setting to want else null
        }.toMap()

        /** What to write: each switch Settings shows whose state isn't stored yet. Hidden ones keep what they had. */
        fun toStore(stored: Map<Setting, Boolean>, now: Switches): Map<Setting, Boolean> = Setting.entries.mapNotNull { setting ->
            val has = setting.of(now) ?: return@mapNotNull null
            if (stored[setting] != has) setting to has else null
        }.toMap()
    }
}
