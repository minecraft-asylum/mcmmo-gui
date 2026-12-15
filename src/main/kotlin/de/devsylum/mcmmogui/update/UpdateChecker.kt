package de.devsylum.mcmmogui.update

import de.devsylum.mcmmogui.MenuCommand
import de.devsylum.mcmmogui.platform.Platform
import de.devsylum.mcmmogui.platform.Tasks
import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** Asks Modrinth for its version list, and Hangar while Modrinth doesn't list the project; nothing about the server is sent. */
class UpdateChecker(
    private val plugin: JavaPlugin,
    private val platform: Platform,
    private val tasks: Tasks,
    private val jar: File,
    private val autoUpdate: Boolean,
    private val delay: Duration,
) : Listener {

    private val current = plugin.description.version
    private val http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val agent = "minecraft-asylum/mcmmo-gui/$current (${Release.PROJECT_PAGE})"
    private val command = updateCommand(plugin.name)
    // Folia runs the Paper platform, but only takes releases that list it
    private val software = Platform.software(platform.name)

    @Volatile private var found: Updates? = null
    @Volatile private var staged: Release? = null
    @Volatile private var failedLast = false
    private val staging = AtomicBoolean()

    fun start() {
        plugin.server.pluginManager.registerEvents(this, plugin)
        tasks.repeatAsync(FIRST_CHECK, INTERVAL) { check() }
    }

    /** Off the server's threads. */
    private fun fetch(): Updates {
        return Updates(current, minecraft(), software.lowercase(), releases(::get))
    }

    /** Off the server's threads. */
    private fun check() {
        val updates = try {
            fetch()
        } catch (e: Exception) {
            // A host without internet shouldn't repeat it every check
            if (!failedLast) plugin.logger.warning(couldNotCheck(e))
            failedLast = true
            return
        }
        failedLast = false
        val before = found
        found = updates
        announcements(Texts.current, updates, before, current).forEach(plugin.logger::info)
        if (autoUpdate) updates.newest?.let(::stage)
    }

    /** Auto-update: only once a release has been out for [delay]. */
    private fun stage(release: Release) {
        if (release.published.plus(delay).isAfter(Instant.now()) || stagedCovers(release) || blocker(release) != null) return
        try {
            download(release)
            plugin.logger.info(Texts.current.get("update.staged", release.version))
        } catch (e: Exception) {
            plugin.logger.warning("Could not download mcMMO GUI ${release.version}: ${e.message ?: e}")
        }
    }

    /**
     * `/skills update`: an admin's choice, so no [delay], and whether [autoUpdate] is on doesn't matter. The rest
     * holds: a release (no beta), for this Minecraft version and server software, the listed checksum. [reply] is
     * called on [sender]'s thread, once or more.
     */
    fun stageNow(sender: CommandSender, reply: (String) -> Unit) {
        if (!staging.compareAndSet(false, true)) {
            reply("mcMMO GUI is already checking for new versions; the answer follows.")
            return
        }
        val answer: (String) -> Unit = { line -> tasks.later(sender) { reply(line) } }
        val by = sender.name
        tasks.async {
            try {
                pickAndStage(by, answer)
            } finally {
                staging.set(false)
            }
        }
    }

    /** Off the server's threads. */
    private fun pickAndStage(by: String, reply: (String) -> Unit) {
        val updates = try {
            fetch()
        } catch (e: Exception) {
            reply("Nothing staged: ${couldNotCheck(e)}")
            return
        }
        found = updates
        val server = "$software ${minecraft()}"
        val release = updates.newest ?: run {
            val unfit = updates.unfit?.let { " ${it.version} doesn't run on $server. Changelog: ${it.page}" } ?: ""
            reply("Nothing staged: no release newer than $current for $server.$unfit")
            return
        }
        if (stagedCovers(release)) {
            reply(Texts.current.get("update.staged", staged!!.version))
            return
        }
        blocker(release)?.let {
            reply("Nothing staged for mcMMO GUI ${release.version}: $it.")
            return
        }
        try {
            download(release)
        } catch (e: Exception) {
            reply("Nothing staged: could not download mcMMO GUI ${release.version} (${e.message ?: e}).")
            return
        }
        plugin.logger.info("$by staged mcMMO GUI ${release.version} (running $current) in ${plugin.server.updateFolderFile.path}")
        reply(Texts.current.get("update.staged", release.version))
    }

    /** What is staged already is as new or newer: the auto-update doesn't replace what an admin staged with an older version. */
    private fun stagedCovers(release: Release): Boolean = staged?.let { !Updates.isNewer(it.version, release.version) } == true

    private fun blocker(release: Release): String? = when {
        release.file == null -> "no file is listed for it"
        // An update folder that is the plugins folder itself would load both jars
        plugin.server.updateFolderFile.absoluteFile == jar.absoluteFile.parentFile ->
            "the update folder is the plugins folder (settings.update-folder in bukkit.yml)"
        else -> null
    }

    /** After [blocker]: into the update folder, under the running jar's name, which the server swaps in at its next start. */
    private fun download(release: Release) {
        download(http, agent, checkNotNull(release.file), File(plugin.server.updateFolderFile, jar.name))
        staged = release
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        if (!player.hasPermission(PERMISSION)) return
        // What a click on the notice stages, so the line names that version
        val newest = found?.newest
        val done = staged
        val notice = when {
            done != null && (newest == null || !Updates.isNewer(done.version, newest.version)) ->
                text(Texts.current.get("update.staged", done.version), NamedTextColor.YELLOW).clickEvent(ClickEvent.openUrl(done.page))
            newest != null -> availableNotice(Texts.current, newest, current, command)
            else -> return
        }
        platform.send(player, notice)
    }

    private fun get(uri: URI): String {
        val response = http.send(request(uri, agent), HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) throw HttpStatus(uri, response.statusCode())
        return response.body()
    }

    private fun minecraft(): String = minecraftVersion(Bukkit.getBukkitVersion())

    companion object {
        /** Told on join, and `/skills update`. */
        const val PERMISSION = "mcmmo-gui.update"
        const val ARGUMENT = "update"
        private val MODRINTH = URI.create("https://api.modrinth.com/v2/project/${Release.PROJECT}/version")
        // Newest first; one page of releases is plenty, since only the newest that fits matters
        private val HANGAR = URI.create("https://hangar.papermc.io/api/v1/projects/minoneer/mcMMO-GUI/versions?channel=Release&limit=25")
        private val TIMEOUT: Duration = Duration.ofSeconds(10)
        private val FIRST_CHECK: Duration = Duration.ofSeconds(30)
        val INTERVAL: Duration = Duration.ofHours(12)

        /** Modrinth's list; Hangar's only while Modrinth answers 404, which it does until it has approved the project. */
        internal fun releases(get: (URI) -> String): List<Release> {
            val modrinth = try {
                get(MODRINTH)
            } catch (e: HttpStatus) {
                if (e.status != 404) throw e
                return Release.parseHangar(get(HANGAR)) ?: throw IllegalStateException("Hangar sent no version list")
            }
            return Release.parseList(modrinth) ?: throw IllegalStateException("Modrinth sent no version list")
        }

        /** Into [target] only once the download matches its checksum, so a broken one never replaces anything. */
        internal fun download(http: HttpClient, agent: String, file: Release.RemoteFile, target: File) {
            val folder = target.absoluteFile.parentFile
            folder.mkdirs()
            val temp = File.createTempFile("mcMMO-GUI-", ".part", folder)
            try {
                val uri = URI.create(file.url)
                val response = http.send(request(uri, agent), HttpResponse.BodyHandlers.ofFile(temp.toPath()))
                if (response.statusCode() !in 200..299) throw HttpStatus(uri, response.statusCode())
                if (!file.matches(temp.toPath())) throw IllegalStateException("the download doesn't match its ${file.checksum.jdk}")
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } finally {
                temp.delete()
            }
        }

        private fun request(uri: URI, agent: String) = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("User-Agent", agent).GET().build()

        /** `/mcmmo-gui:skills update`: Bukkit's prefix for [pluginName]'s own command, which no other plugin's /skills takes. */
        fun updateCommand(pluginName: String): String = "/${pluginName.lowercase(Locale.ROOT)}:${MenuCommand.NAME} $ARGUMENT"

        /** For the console, once per new version: the newest release this server can run, which `/skills update` stages. */
        internal fun announcements(texts: Texts, updates: Updates, before: Updates?, current: String): List<String> {
            val newest = updates.newest ?: return emptyList()
            if (newest.version == before?.newest?.version) return emptyList()
            return listOf(texts.get("update.available", newest.version, current, newest.page))
        }

        /** On join: clicking it runs [command], which stages [release] (or whatever is newest by then). */
        internal fun availableNotice(texts: Texts, release: Release, current: String, command: String): Component =
            text(texts.get("update.available", release.version, current, release.page), NamedTextColor.YELLOW)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(text(texts.get("update.click"))))

        internal fun couldNotCheck(e: Exception): String =
            "Could not check for new versions (${e.message ?: e}). Check for them here: ${Release.DOWNLOAD_PAGE}"

        /** "1.21.8-R0.1-SNAPSHOT" → "1.21.8", "26.3.build.265-stable" → "26.3". */
        fun minecraftVersion(bukkit: String): String =
            Regex("^\\d+(\\.\\d+){0,2}").find(bukkit)?.value ?: bukkit.substringBefore('-')

        /** "3d", "12h", "30m"; days when the unit is missing. */
        fun parseDuration(text: String): Duration? {
            val match = Regex("^(\\d+)\\s*([dhm]?)$").matchEntire(text.trim().lowercase()) ?: return null
            val n = match.groupValues[1].toLong()
            return when (match.groupValues[2]) {
                "h" -> Duration.ofHours(n)
                "m" -> Duration.ofMinutes(n)
                else -> Duration.ofDays(n)
            }
        }
    }
}

/** A status outside 2xx. */
internal class HttpStatus(uri: URI, val status: Int) : IllegalStateException("${uri.host} answered $status")
