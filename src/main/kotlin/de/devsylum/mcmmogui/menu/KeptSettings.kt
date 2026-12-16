package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.datatypes.player.McMMOPlayer
import de.devsylum.mcmmogui.platform.Task
import de.devsylum.mcmmogui.platform.Tasks
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The switches on Settings that are kept across logins, by their key in the player's data. */
enum class Setting(val key: String) {
    ABILITIES("super-abilities"),
    NOTIFICATIONS("skill-messages"),
    SOUND("level-up-sound"),
    XP_BARS("xp-bars"),
    /** Whether teleports to the player are on (/ptp toggle): Off against Ask me and On, on the party's "Teleports to me". */
    TELEPORTS("party-teleports"),
    /** Whether they need confirming (/ptp acceptany): Ask me against On; kept while Off, for when it is on again. */
    TELEPORT_CONFIRM("party-teleport-confirm"),
    ;

    /** Its state in [switches]; null where Settings hides it. */
    fun of(switches: Switches): Boolean? = when (this) {
        ABILITIES -> switches.abilities
        NOTIFICATIONS -> switches.notifications
        SOUND -> switches.sound
        XP_BARS -> switches.xpBars
        TELEPORTS -> switches.teleports
        TELEPORT_CONFIRM -> switches.teleportConfirm
    }
}

/**
 * mcMMO forgets its four personal switches and the two party teleport settings at logout; this keeps them, in the player's own data (PersistentDataContainer,
 * on this server only), and puts them back quietly once mcMMO has the player loaded.
 *
 * What is stored is mcMMO's state read back, not the clicks: after a switch in the menu, and at quit (or shutdown), so
 * that the typed commands (/mcability, /mcnotify, /mclevelupsound, /mmoxpbar, /ptp toggle, /ptp acceptany) count as well. Reading it back at quit is
 * the one point every path passes; the commands themselves can't be watched reliably (console, other plugins'
 * performCommand, aliases), and a crash loses only what was typed since the player's last switch in the menu. A switch Settings hides (no permission,
 * off on the server, older mcMMO; for the teleport settings, /ptp's permission and mcMMO's party system, whether the
 * player is in a party or not) is neither stored nor restored, and its stored value is kept for when it shows again.
 *
 * mcMMO's McMMOPlayerProfileLoadEvent can't be the trigger: it fires on the loading thread before the McMMOPlayer is
 * tracked (PlayerProfileLoadingTask schedules ApplySuccessfulProfile, then calls the event), so UserManager has no
 * player yet. The join waits for the McMMOPlayer instead.
 *
 * Each player's part runs on that player's thread; on Folia players in other regions are handled at the same time,
 * hence the concurrent maps. A player's own set of [unrestored] switches is only touched from their thread.
 */
class KeptSettings(
    private val plugin: Plugin,
    private val tasks: Tasks,
    private val source: McmmoSource,
    private val extras: McmmoExtras,
) : Listener {

    private val keys = Setting.entries.associateWith { NamespacedKey(plugin, it.key) }

    // Joined, waiting for mcMMO's profile
    private val pending = ConcurrentHashMap<UUID, Wait>()
    // Restored, or switched in the menu: what mcMMO has for them is their choice, not its defaults, and is stored
    private val ready = ConcurrentHashMap.newKeySet<UUID>()
    // Switches whose restore failed: mcMMO has its default, not the player's choice, so the stored value stays until
    // the player flips that switch in the menu (a typed command can't be told apart from mcMMO's default)
    private val unrestored = ConcurrentHashMap<UUID, MutableSet<Setting>>()
    // Logged once each
    private val failed = ConcurrentHashMap.newKeySet<Setting>()

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(event: PlayerJoinEvent) = await(event.player)

    /**
     * The plugin started (or was reloaded) with players online: each is restored like a join. Where mcMMO kept its
     * players, their state is what [saveAll] stored and nothing changes; where it reloaded too, they are put back.
     */
    fun start() {
        for (player in plugin.server.onlinePlayers) await(player)
    }

    /** Waits for mcMMO's McMMOPlayer, then restores. */
    private fun await(player: Player) {
        // In [pending] before its task is scheduled: from [start], on Folia the first run is on the player's thread,
        // not this one, and may come before [Tasks.repeat] returns
        val wait = Wait()
        pending.put(player.uniqueId, wait)?.cancel()
        ready.remove(player.uniqueId)
        unrestored.remove(player.uniqueId)
        var waited = 0L
        val task = tasks.repeat(player, 1L, POLL_TICKS) { task ->
            waited += POLL_TICKS
            if (!player.isOnline || pending[player.uniqueId] !== wait) return@repeat task.cancel()
            val mmo = source.profile(player)
            if (mmo == null) {
                if (waited >= GIVE_UP_TICKS) {
                    pending.remove(player.uniqueId, wait)
                    task.cancel()
                }
                return@repeat
            }
            pending.remove(player.uniqueId, wait)
            task.cancel()
            restore(player, mmo)
        }
        wait.started(task)
    }

    private fun restore(player: Player, mmo: McMMOPlayer) {
        ready += player.uniqueId
        val left = HashSet<Setting>()
        for ((setting, on) in toRestore(read(player), extras.switches(player, mmo))) {
            if (extras.set(mmo, setting, on)) continue
            left += setting
            if (failed.add(setting)) {
                plugin.logger.warning("Could not restore the ${setting.key} switch (${player.name}); it stays as mcMMO starts it")
            }
        }
        if (left.isNotEmpty()) unrestored[player.uniqueId] = left
    }

    /**
     * Before a switch in the menu: should the wait for mcMMO still be on (the menu found the McMMOPlayer before the
     * next poll did), the restore runs now, so the switch lands on the player's kept settings rather than mcMMO's
     * defaults, which [chosen] would then store over the others.
     */
    fun switching(player: Player, mmo: McMMOPlayer) {
        val wait = pending.remove(player.uniqueId) ?: return
        wait.cancel()
        restore(player, mmo)
    }

    /** After a switch in the menu that changed [changed]: mcMMO's state, the switch included, stored now. */
    fun chosen(player: Player, changed: Set<Setting>) {
        pending.remove(player.uniqueId)?.cancel()
        ready += player.uniqueId
        unrestored[player.uniqueId]?.removeAll(changed)
        save(player)
    }

    /** Before mcMMO's own quit listener (MONITOR), which drops the McMMOPlayer; player data is saved after the event. */
    @EventHandler(priority = EventPriority.LOW)
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        pending.remove(player.uniqueId)?.cancel()
        save(player)
        ready.remove(player.uniqueId)
        unrestored.remove(player.uniqueId)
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
        val now = extras.switches(player, mmo)
        for ((setting, on) in toStore(read(player), now, unrestored[player.uniqueId].orEmpty())) data.set(keys.getValue(setting), PersistentDataType.BOOLEAN, on)
    }

    private fun read(player: Player): Map<Setting, Boolean> {
        val data = player.persistentDataContainer
        return Setting.entries.mapNotNull { setting -> data.get(keys.getValue(setting), PersistentDataType.BOOLEAN)?.let { setting to it } }.toMap()
    }

    /**
     * A player's wait for mcMMO, whose task is scheduled after it is in [pending]: cancelled before that, the task is
     * stopped once it is [started].
     */
    internal class Wait : Task {
        @Volatile
        private var cancelled = false
        @Volatile
        private var task: Task? = null

        fun started(task: Task) {
            this.task = task
            if (cancelled) task.cancel()
        }

        override fun cancel() {
            cancelled = true
            task?.cancel()
        }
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

        /**
         * What to write: each switch Settings shows whose state isn't stored yet. Hidden ones keep what they had, and
         * so do [unrestored] ones, whose restore failed: mcMMO has its default for them, not the player's choice.
         */
        fun toStore(stored: Map<Setting, Boolean>, now: Switches, unrestored: Set<Setting> = emptySet()): Map<Setting, Boolean> =
            Setting.entries.mapNotNull { setting ->
                val has = setting.of(now) ?: return@mapNotNull null
                if (setting in unrestored) return@mapNotNull null
                if (stored[setting] != has) setting to has else null
            }.toMap()

        /** The switches that differ between [before] and [after]: what a switch in the menu changed. */
        fun changed(before: Switches, after: Switches): Set<Setting> = Setting.entries.filter { it.of(before) != it.of(after) }.toSet()
    }
}
