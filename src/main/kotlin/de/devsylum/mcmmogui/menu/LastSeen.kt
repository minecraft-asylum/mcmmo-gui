package de.devsylum.mcmmogui.menu

import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * When players were last seen, for the party screens' "offline for 2 days". An offline player's last-played time is
 * in their player data file, which Paper reads and decompresses for every ask: here it is read once per player, off
 * the main thread, and a quit seen since overrides it. Until then the screens leave the time out.
 */
class LastSeen(private val plugin: Plugin) {

    private val known = ConcurrentHashMap<UUID, Long>()
    private val asked = ConcurrentHashMap.newKeySet<UUID>()

    /** Milliseconds since the epoch; null while not known yet, or never played. Main thread. */
    fun of(uuid: UUID): Long? {
        known[uuid]?.let { return it.takeIf { at -> at > 0 } }
        if (asked.add(uuid)) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
                val at = try {
                    Bukkit.getOfflinePlayer(uuid).lastPlayed
                } catch (e: Exception) {
                    0L
                }
                known.putIfAbsent(uuid, at)
            })
        }
        return null
    }

    fun quit(uuid: UUID) {
        known[uuid] = System.currentTimeMillis()
    }
}
