package de.devsylum.mcmmogui.platform

import org.bukkit.Bukkit
import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Paper's region schedulers, Folia's own: a player's task on the player's entity scheduler, the console's on the
 * global region, the rest on the async scheduler. On Paper all but the async one run on the main thread, at the
 * next tick as Bukkit's scheduler does; on Folia on the thread that owns the player. A player's task is dropped once
 * the player has left (the entity scheduler retires it).
 */
class PaperTasks(private val plugin: Plugin) : Tasks {

    override fun later(sender: CommandSender, task: () -> Unit) {
        when (sender) {
            // A player, or a command block minecart
            is Entity -> sender.scheduler.run(plugin, { task() }, null)
            // A command block: its output belongs to the region it stands in
            is BlockCommandSender -> Bukkit.getRegionScheduler().execute(plugin, sender.block.location, Runnable { task() })
            else -> Bukkit.getGlobalRegionScheduler().execute(plugin, Runnable { task() })
        }
    }

    override fun now(player: Player, task: () -> Unit) {
        if (Bukkit.isOwnedByCurrentRegion(player)) task() else later(player, task)
    }

    override fun repeat(player: Player, delay: Long, period: Long, task: (Task) -> Unit): Task {
        val handle = Repeating(task)
        val scheduled = player.scheduler.runAtFixedRate(plugin, { handle.tick() }, null, delay.coerceAtLeast(1), period)
        // Null: the player has left already
        if (scheduled == null) handle.cancel() else handle.started { scheduled.cancel() }
        return handle
    }

    override fun async(task: () -> Unit) {
        Bukkit.getAsyncScheduler().runNow(plugin) { task() }
    }

    override fun repeatAsync(delay: Duration, period: Duration, task: () -> Unit) {
        Bukkit.getAsyncScheduler().runAtFixedRate(plugin, { task() }, delay.toMillis(), period.toMillis(), TimeUnit.MILLISECONDS)
    }
}
