package de.devsylum.mcmmogui.platform

import de.devsylum.mcmmogui.menu.Button
import de.devsylum.mcmmogui.menu.Screen
import de.devsylum.mcmmogui.menu.Skin
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.event.player.PlayerCustomClickEvent
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.plugin.Plugin
import java.util.UUID

/** Compiled against Paper 1.21.7's API. */
class PaperPlatform : Platform {

    override val name = "Paper"

    override fun show(player: Player, screen: Screen) = player.showDialog(dialog(screen))

    /** Paper 1.21.7's Adventure 4.23 has no closeDialog; there SkillMenu.close's closeInventory closes the dialog alone. */
    override fun closeDialog(player: Player) {
        if (CAN_CLOSE_DIALOG) player.closeDialog()
    }

    override fun send(sender: CommandSender, message: Component) = sender.sendMessage(message)


    override fun cachedUuid(name: String): UUID? = Bukkit.getOfflinePlayerIfCached(name)?.uniqueId

    /** The textures property as the client sent it at login, with Mojang's signature. */
    override fun skin(player: Player): Skin? =
        player.playerProfile.properties.firstOrNull { it.name == "textures" }?.let { Skin(it.value, it.signature) }

    override fun tasks(plugin: Plugin): Tasks = PaperTasks(plugin)

    override fun listenClicks(plugin: Plugin, onClick: (Player, Key, (String) -> String?) -> Unit) {
        plugin.server.pluginManager.registerEvents(object : Listener {
            @EventHandler
            fun onClick(event: PlayerCustomClickEvent) {
                val player = (event.commonConnection as? PlayerGameConnection)?.player ?: return
                val response = event.dialogResponseView
                onClick(player, event.identifier) { key -> response?.getText(key) }
            }
        }, plugin)
    }

    override fun dialog(screen: Screen): Dialog {
        val base = DialogBase.builder(screen.title)
            .canCloseWithEscape(true)
            .pause(false)
            // On Java, CLOSE goes back to the game before the next dialog arrives, which recentres the mouse.
            // Bedrock's form closes on a tap anyway: see Screens.forBedrock
            .afterAction(if (screen.closeOnClick) DialogBase.DialogAfterAction.CLOSE else DialogBase.DialogAfterAction.NONE)
            .body(screen.body.map { DialogBody.plainMessage(it.text, it.width) })
            .inputs(screen.inputs.map { DialogInput.text(it.key, it.label).initial(it.initial.take(it.maxLength)).maxLength(it.maxLength).width(it.width).build() })
            .build()
        val exit = screen.exit?.let(::button)
        val type = when {
            screen.confirmation -> {
                val (yes, no) = screen.buttons.map(::button).also { require(it.size == 2) { "a confirmation has two buttons" } }
                DialogType.confirmation(yes, no)
            }
            screen.buttons.isEmpty() -> DialogType.notice(requireNotNull(exit) { "a dialog without buttons needs its exit" })
            else -> DialogType.multiAction(screen.buttons.map(::button), exit, screen.columns)
        }
        return Dialog.create { it.empty().base(base).type(type) }
    }

    // Every button gets its own label and a custom click: Bedrock shows Paper's default "gui.ok" as an empty button,
    // and a button without action would leave the client waiting for an answer that never comes
    private fun button(button: Button): ActionButton =
        ActionButton.create(button.label, button.tooltip, button.width, DialogAction.customClick(button.key, null))

    companion object {
        /** Asked of Paper's own Adventure: Audience.closeDialog is 4.24+ (Paper 1.21.8). */
        private val CAN_CLOSE_DIALOG: Boolean = try {
            Audience::class.java.getMethod("closeDialog")
            true
        } catch (_: ReflectiveOperationException) {
            false
        } catch (_: LinkageError) {
            false
        }
    }
}
