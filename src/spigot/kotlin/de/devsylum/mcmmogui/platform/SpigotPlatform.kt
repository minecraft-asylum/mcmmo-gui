package de.devsylum.mcmmogui.platform

import de.devsylum.mcmmogui.menu.Button
import de.devsylum.mcmmogui.menu.Screen
import de.devsylum.mcmmogui.menu.Skin
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.md_5.bungee.api.chat.BaseComponent
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import net.md_5.bungee.api.dialog.ConfirmationDialog
import net.md_5.bungee.api.dialog.Dialog
import net.md_5.bungee.api.dialog.DialogBase
import net.md_5.bungee.api.dialog.MultiActionDialog
import net.md_5.bungee.api.dialog.NoticeDialog
import net.md_5.bungee.api.dialog.action.ActionButton
import net.md_5.bungee.api.dialog.action.CustomClickAction
import net.md_5.bungee.api.dialog.body.PlainMessageBody
import net.md_5.bungee.api.dialog.input.TextInput
import net.md_5.bungee.chat.ComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCustomClickEvent
import org.bukkit.plugin.Plugin
import org.bukkit.profile.PlayerTextures
import java.util.Base64
import java.util.UUID

/** Spigot has no Adventure: plugin.yml loads it as a library, and every component goes through JSON ([Bungee]). */
class SpigotPlatform : Platform {

    override val name = "Spigot"

    override fun show(player: Player, screen: Screen) = player.showDialog(Bungee.dialog(screen))

    override fun dialog(screen: Screen): Dialog = Bungee.dialog(screen)

    override fun closeDialog(player: Player) = player.clearDialog()

    override fun send(sender: CommandSender, message: Component) = sender.spigot().sendMessage(Bungee.component(message))


    /** Only online players: Spigot's lookup by name may ask Mojang, on the main thread. */
    override fun cachedUuid(name: String): UUID? = Bukkit.getPlayerExact(name)?.uniqueId

    /**
     * Spigot's profile gives the skin's address, not the property: written as the property says it, unsigned, which
     * the client draws all the same.
     */
    override fun skin(player: Player): Skin? {
        val textures = player.playerProfile.textures
        val url = textures.skin ?: return null
        val model = if (textures.skinModel == PlayerTextures.SkinModel.SLIM) ""","metadata":{"model":"slim"}""" else ""
        val json = """{"textures":{"SKIN":{"url":"$url"$model}}}"""
        return Skin(Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8)), null)
    }

    override fun tasks(plugin: Plugin): Tasks = SpigotTasks(plugin)

    override fun listenClicks(plugin: Plugin, onClick: (Player, Key, (String) -> String?) -> Unit) {
        plugin.server.pluginManager.registerEvents(object : Listener {
            @EventHandler
            fun onClick(event: PlayerCustomClickEvent) {
                val id = event.id
                val data = event.data
                onClick(event.player, Key.key(id.namespace, id.key)) { key -> Bungee.text(data, key) }
            }
        }, plugin)
    }
}

/** Pure. */
object Bungee {

    private val gson = GsonComponentSerializer.gson()

    /** Adventure writes the newest Minecraft's JSON, which BungeeCord reads in every version. */
    fun component(component: Component): BaseComponent = ComponentSerializer.deserialize(gson.serialize(component))

    fun dialog(screen: Screen): Dialog {
        val base = DialogBase(component(screen.title))
            .canCloseWithEscape(true)
            .pause(false)
            // See PaperPlatform
            .afterAction(if (screen.closeOnClick) DialogBase.AfterAction.CLOSE else DialogBase.AfterAction.NONE)
            .body(screen.body.map { PlainMessageBody(component(it.text), it.width) })
            .inputs(screen.inputs.map { TextInput(it.key, it.width, component(it.label), true, it.initial.take(it.maxLength), it.maxLength) })
        val exit = screen.exit?.let(::button)
        return when {
            screen.confirmation -> {
                val (yes, no) = screen.buttons.map(::button).also { require(it.size == 2) { "a confirmation has two buttons" } }
                ConfirmationDialog(base, yes, no)
            }
            screen.buttons.isEmpty() -> NoticeDialog(base, requireNotNull(exit) { "a dialog without buttons needs its exit" })
            else -> MultiActionDialog(base, screen.buttons.map(::button), screen.columns, exit)
        }
    }

    /** A text field's value in the click's payload, which Spigot hands over as JSON. */
    fun text(data: JsonElement?, key: String): String? {
        val field = (data as? JsonObject)?.get(key) ?: return null
        return if (field.isJsonPrimitive) field.asString else null
    }

    private fun button(button: Button): ActionButton =
        ActionButton(component(button.label), button.tooltip?.let(::component), button.width, CustomClickAction(button.key.asString()))
}
