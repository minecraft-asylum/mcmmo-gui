package de.devsylum.mcmmogui.update

import de.devsylum.mcmmogui.platform.Platform
import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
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
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.HexFormat
import java.util.concurrent.atomic.AtomicBoolean

/** The one request is `GET api.modrinth.com/v2/project/mcmmo-gui/version`; nothing about the server is sent. */
class UpdateChecker(
    private val plugin: JavaPlugin,
    private val platform: Platform,
    private val jar: File,
    private val autoUpdate: Boolean,
    private val delay: Duration,
) : Listener {

    private val current = plugin.description.version
    private val http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val agent = "minecraft-asylum/mcmmo-gui/$current (${Release.PROJECT_PAGE})"

    @Volatile private var found: Updates? = null
    @Volatile private var staged: Release? = null
    @Volatile private var failedLast = false
    private val staging = AtomicBoolean()

    fun start() {
        plugin.server.pluginManager.registerEvents(this, plugin)
        val ticks = INTERVAL.seconds * 20
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, Runnable { check() }, 20L * 30, ticks)
    }

    /** Off the main thread. */
    private fun fetch(): Updates {
        val body = get(URI.create("$API/v2/project/${Release.PROJECT}/version"))
        return Updates(current, minecraft(), platform.name.lowercase(), Release.parseList(body) ?: throw IllegalStateException("not a version list"))
    }

    /** Off the main thread. */
    private fun check() {
        val updates = try {
            fetch()
        } catch (e: Exception) {
            // A host without internet shouldn't repeat it every check
            if (!failedLast) {
                if (notListedYet(e)) plugin.logger.info(NOT_LISTED_YET)
                else plugin.logger.warning(couldNotCheck(e))
            }
            failedLast = true
            return
        }
        failedLast = false
        val before = found
        found = updates
        updates.update?.takeIf { it.version != before?.update?.version }?.let {
            plugin.logger.info(Texts.current.get("update.available", it.version, current, it.page))
        }
        updates.newMajor?.takeIf { it.version != before?.newMajor?.version }?.let {
            plugin.logger.info("mcMMO GUI ${it.version} is a new major version, not installed automatically: ${it.page}")
        }
        if (autoUpdate) updates.update?.let(::stage)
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
     * `/skills update`: an admin's choice, so no [delay], any major version, and whether [autoUpdate] is on doesn't
     * matter. The rest holds: a release (no beta), for this Minecraft version and server software, Modrinth's
     * SHA-512. [reply] is called on the main thread, once or more.
     */
    fun stageNow(by: String, reply: (String) -> Unit) {
        if (!staging.compareAndSet(false, true)) {
            reply("mcMMO GUI is already asking Modrinth; the answer follows.")
            return
        }
        val answer: (String) -> Unit = { line -> Bukkit.getScheduler().runTask(plugin, Runnable { reply(line) }) }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
            try {
                pickAndStage(by, answer)
            } finally {
                staging.set(false)
            }
        })
    }

    /** Off the main thread. */
    private fun pickAndStage(by: String, reply: (String) -> Unit) {
        val updates = try {
            fetch()
        } catch (e: Exception) {
            reply(if (notListedYet(e)) NOT_LISTED_YET else "Nothing staged: ${couldNotCheck(e)}")
            return
        }
        found = updates
        val server = "${platform.name} ${minecraft()}"
        val release = updates.newest ?: run {
            val unfit = updates.newMajor?.let { " ${it.version} is out, but not for $server: ${it.page}" } ?: ""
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
        if (Updates.major(release.version) != Updates.major(current)) {
            reply("${release.version} is a new major version; what changed: ${release.page}")
        }
    }

    /** What is staged already is as new or newer: the auto-update doesn't replace an admin's new major version with a smaller step. */
    private fun stagedCovers(release: Release): Boolean = staged?.let { !Updates.isNewer(it.version, release.version) } == true

    private fun blocker(release: Release): String? = when {
        release.file == null -> "Modrinth lists no file for it"
        // An update folder that is the plugins folder itself would load both jars
        plugin.server.updateFolderFile.absoluteFile == jar.absoluteFile.parentFile ->
            "the update folder is the plugins folder (settings.update-folder in bukkit.yml)"
        else -> null
    }

    /** After [blocker]: into the update folder, under the running jar's name, which the server swaps in at its next start. */
    private fun download(release: Release) {
        val file = checkNotNull(release.file)
        val folder = plugin.server.updateFolderFile
        folder.mkdirs()
        val temp = File.createTempFile("mcMMO-GUI-", ".part", folder)
        try {
            val response = http.send(request(URI.create(file.url)), HttpResponse.BodyHandlers.ofFile(temp.toPath()))
            if (response.statusCode() !in 200..299) throw IllegalStateException("Modrinth answered ${response.statusCode()}")
            val digest = MessageDigest.getInstance("SHA-512").digest(Files.readAllBytes(temp.toPath()))
            if (!HexFormat.of().formatHex(digest).equals(file.sha512, ignoreCase = true)) throw IllegalStateException("the download doesn't match its SHA-512")
            Files.move(temp.toPath(), File(folder, jar.name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            temp.delete()
        }
        staged = release
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        if (!player.hasPermission(PERMISSION)) return
        val update = found?.update
        val done = staged
        val (line, page) = when {
            done != null && (update == null || !Updates.isNewer(done.version, update.version)) ->
                Texts.current.get("update.staged", done.version) to done.page
            update != null -> Texts.current.get("update.available", update.version, current, update.page) to update.page
            else -> return
        }
        platform.send(player, text(line, NamedTextColor.YELLOW).clickEvent(ClickEvent.openUrl(page)))
    }

    private fun get(uri: URI): String {
        val response = http.send(request(uri), HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) throw ModrinthStatus(response.statusCode())
        return response.body()
    }

    private fun request(uri: URI) = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("User-Agent", agent).GET().build()

    private fun minecraft(): String = minecraftVersion(Bukkit.getBukkitVersion())

    companion object {
        /** Told on join, and `/skills update`. */
        const val PERMISSION = "mcmmo-gui.update"
        const val ARGUMENT = "update"
        private const val API = "https://api.modrinth.com"
        private val TIMEOUT: Duration = Duration.ofSeconds(10)
        val INTERVAL: Duration = Duration.ofHours(12)

        /** Until Modrinth has approved the project, it answers 404 for it: expected, so an info, not a warning. */
        internal const val NOT_LISTED_YET =
            "Automatic updates aren't available yet and start in a few weeks. Until then, check for new versions here: ${Release.DOWNLOAD_PAGE}"

        internal fun notListedYet(e: Exception): Boolean = e is ModrinthStatus && e.status == 404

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

/** Modrinth answered with a status outside 2xx. */
internal class ModrinthStatus(val status: Int) : IllegalStateException("Modrinth answered $status")
