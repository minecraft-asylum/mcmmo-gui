package de.devsylum.mcmmogui.platform

import de.devsylum.mcmmogui.menu.Screen
import de.devsylum.mcmmogui.menu.Skin
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.logging.Logger

/**
 * Paper and Spigot each have their own dialog API and click event, and only Paper sends Adventure components. Folia
 * is Paper here, with Paper's schedulers ([tasks]) doing what matters there.
 */
interface Platform {

    val name: String

    fun show(player: Player, screen: Screen)

    /** Built, not shown: for SelfCheck. */
    fun dialog(screen: Screen): Any

    /** A dialog only, not an inventory. */
    fun closeDialog(player: Player)

    fun send(sender: CommandSender, message: Component)

    /** Without asking Mojang; null leaves the head to the client. */
    fun cachedUuid(name: String): UUID?

    /** An online player's skin, as the server has it; null where it has none (offline mode without a skin plugin). */
    fun skin(player: Player): Skin?

    /** [onClick] may be called on any thread; its third argument reads the dialog's text fields by key. */
    fun listenClicks(plugin: Plugin, onClick: (Player, Key, (String) -> String?) -> Unit)

    /** Where [plugin]'s code runs: a player's thread, the global one, off them. */
    fun tasks(plugin: Plugin): Tasks

    companion object {
        private const val PAPER = "de.devsylum.mcmmogui.platform.PaperPlatform"
        private const val SPIGOT = "de.devsylum.mcmmogui.platform.SpigotPlatform"

        /** Each platform class is loaded only where its API exists, so the other's never links. */
        fun detect(logger: Logger): Platform? {
            val className = when {
                exists("io.papermc.paper.dialog.Dialog") && exists("io.papermc.paper.event.player.PlayerCustomClickEvent") -> PAPER
                exists("net.md_5.bungee.api.dialog.Dialog") && exists("org.bukkit.event.player.PlayerCustomClickEvent") &&
                    Player::class.java.methods.any { it.name == "showDialog" } -> SPIGOT
                else -> return null
            }
            return try {
                Class.forName(className).getConstructor().newInstance() as Platform
            } catch (e: ReflectiveOperationException) {
                logger.severe("Could not set up the ${className.substringAfterLast('.')}: $e")
                null
            } catch (e: LinkageError) {
                logger.severe("Could not set up the ${className.substringAfterLast('.')}: $e")
                null
            }
        }

        /** Folia: Paper with a thread per region, which has Paper's dialogs and runs the Paper platform. */
        fun folia(): Boolean = exists("io.papermc.paper.threadedregions.RegionizedServer")

        /**
         * The server software by its own name, which the platform's [name] isn't on Folia: for the log, and, lowercase,
         * the loader a release must list to run here (Folia refuses a jar that doesn't declare it).
         */
        fun software(name: String, folia: Boolean = folia()): String = if (folia) "Folia" else name

        private fun exists(name: String): Boolean = try {
            Class.forName(name, false, Platform::class.java.classLoader)
            true
        } catch (_: ClassNotFoundException) {
            false
        } catch (_: LinkageError) {
            false
        }
    }
}

/** Object components (sprites, heads) exist from 1.21.9; item textures have their own atlas from 1.21.11. */
data class Features(val objects: Boolean, val itemAtlas: Boolean) {
    companion object {
        val ALL = Features(objects = true, itemAtlas = true)

        fun of(version: String, adventureHasObjects: Boolean = adventureHasObjects()): Features {
            val v = parse(version)
            return Features(objects = adventureHasObjects && v >= listOf(1, 21, 9), itemAtlas = v >= listOf(1, 21, 11))
        }

        fun ofServer(): Features = of(Bukkit.getBukkitVersion())

        /** "26.3-R0.1-SNAPSHOT" → [26, 3, 0] */
        internal fun parse(version: String): List<Int> {
            val numbers = Regex("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?").find(version.trim())?.groupValues?.drop(1) ?: emptyList()
            return (0 until 3).map { numbers.getOrNull(it)?.toIntOrNull() ?: 0 }
        }

        private operator fun List<Int>.compareTo(other: List<Int>): Int {
            for (i in indices) if (this[i] != other[i]) return this[i].compareTo(other[i])
            return 0
        }

        /**
         * Paper 1.21.7 and 1.21.8 ship Adventure 4.23 and 4.24, without object components. Asked of Paper's own
         * Adventure, not the newer copy plugin.yml's libraries put beside it.
         */
        private fun adventureHasObjects(): Boolean = try {
            Component::class.java.getMethod("object", Class.forName("net.kyori.adventure.text.object.ObjectContents", false, Component::class.java.classLoader))
            true
        } catch (_: ReflectiveOperationException) {
            false
        } catch (_: LinkageError) {
            false
        }
    }
}
