package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.platform.Tasks
import org.bukkit.Bukkit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * When players were last seen, for the party screens' "offline for 2 days". An offline player's last-played time is
 * in their player data file, which Paper reads and decompresses for every ask: here it is read once per player, off
 * the server's threads, and a quit seen since overrides it. Until then the screens leave the time out.
 */
class LastSeen(private val tasks: Tasks) {

    private val known = ConcurrentHashMap<UUID, Long>()
    private val asked = ConcurrentHashMap.newKeySet<UUID>()

    /** Milliseconds since the epoch; null while not known yet, or never played. Any thread. */
    fun of(uuid: UUID): Long? {
        known[uuid]?.let { return it.takeIf { at -> at > 0 } }
        if (asked.add(uuid)) {
            tasks.async {
                val at = try {
                    Bukkit.getOfflinePlayer(uuid).lastPlayed
                } catch (e: Exception) {
                    0L
                }
                known.putIfAbsent(uuid, at)
            }
        }
        return null
    }

    fun quit(uuid: UUID) {
        known[uuid] = System.currentTimeMillis()
    }
}
