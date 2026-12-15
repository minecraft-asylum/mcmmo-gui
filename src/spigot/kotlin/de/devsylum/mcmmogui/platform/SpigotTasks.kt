package de.devsylum.mcmmogui.platform

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.time.Duration

/** Bukkit's scheduler: everything but [async] on the main thread. A player's task is dropped once the player has left, as on Paper. */
class SpigotTasks(private val plugin: Plugin) : Tasks {

    private val scheduler get() = Bukkit.getScheduler()

    override fun later(sender: CommandSender, task: () -> Unit) {
        scheduler.runTask(plugin, Runnable { if (sender !is Player || sender.isOnline) task() })
    }

    override fun now(player: Player, task: () -> Unit) {
        if (Bukkit.isPrimaryThread()) task() else later(player, task)
    }

    override fun repeat(player: Player, delay: Long, period: Long, task: (Task) -> Unit): Task {
        val handle = Repeating(task)
        val scheduled = scheduler.runTaskTimer(plugin, Runnable { if (player.isOnline) handle.tick() else handle.cancel() }, delay.coerceAtLeast(1), period)
        handle.started { scheduled.cancel() }
        return handle
    }

    override fun async(task: () -> Unit) {
        scheduler.runTaskAsynchronously(plugin, Runnable { task() })
    }

    override fun repeatAsync(delay: Duration, period: Duration, task: () -> Unit) {
        scheduler.runTaskTimerAsynchronously(plugin, Runnable { task() }, ticks(delay), ticks(period))
    }

    private fun ticks(duration: Duration): Long = duration.toMillis() / 50
}
