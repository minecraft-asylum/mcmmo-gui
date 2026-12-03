package de.devsylum.mcmmogui.update

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.util.HexFormat

data class Release(
    val version: String,
    // release, beta or alpha
    val type: String,
    val published: Instant,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val file: File?,
    val page: String,
) {
    /** [algorithm] as [MessageDigest] names it: Modrinth gives SHA-512, Hangar SHA-256. */
    data class File(val url: String, val filename: String, val algorithm: String, val hash: String) {
        fun matches(path: Path): Boolean =
            HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(Files.readAllBytes(path))).equals(hash, ignoreCase = true)
    }

    companion object {
        const val PROJECT = "mcmmo-gui"
        const val PROJECT_PAGE = "https://modrinth.com/plugin/$PROJECT"
        private const val HANGAR_PAGE = "https://hangar.papermc.io/minoneer/mcMMO-GUI"

        /** Where an admin is sent when the check fails. SpigotMC until Modrinth lists the project. */
        const val DOWNLOAD_PAGE = "https://www.spigotmc.org/resources/mcmmo-gui.141036/"

        /** Modrinth's version list. Entries missing a field are left out; null for a body that is no list. */
        fun parseList(body: String): List<Release>? {
            val json = parse(body) ?: return null
            if (!json.isJsonArray) return null
            return json.asJsonArray.mapNotNull { (it as? JsonObject)?.let(::modrinth) }
        }

        /** Hangar's version list, the same way. */
        fun parseHangar(body: String): List<Release>? {
            val result = (parse(body) as? JsonObject)?.get("result")?.takeIf { it.isJsonArray } ?: return null
            return result.asJsonArray.mapNotNull { (it as? JsonObject)?.let(::hangar) }
        }

        private fun parse(body: String): JsonElement? = try {
            JsonParser.parseString(body)
        } catch (_: Exception) {
            null
        }

        private fun modrinth(json: JsonObject): Release? {
            val version = json.string("version_number") ?: return null
            val type = json.string("version_type") ?: return null
            val published = json.instant("date_published") ?: return null
            return Release(version, type, published, json.strings("game_versions") ?: return null, json.strings("loaders") ?: return null,
                primary(json), "$PROJECT_PAGE/version/$version")
        }

        // Modrinth takes the first file as the primary one when none is marked
        private fun primary(json: JsonObject): File? {
            val files = json.get("files")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
            val parsed = files.mapNotNull { element ->
                val file = element as? JsonObject ?: return@mapNotNull null
                val url = file.string("url") ?: return@mapNotNull null
                val name = file.string("filename") ?: return@mapNotNull null
                val sha512 = (file.get("hashes") as? JsonObject)?.string("sha512") ?: return@mapNotNull null
                (file.get("primary")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) to File(url, name, "SHA-512", sha512)
            }
            return (parsed.firstOrNull { it.first } ?: parsed.firstOrNull())?.second
        }

        /** Hangar lists the jar under PAPER only; it is the same jar for Spigot. */
        private fun hangar(json: JsonObject): Release? {
            val version = json.string("name") ?: return null
            val channel = (json.get("channel") as? JsonObject)?.string("name") ?: return null
            val published = json.instant("createdAt") ?: return null
            val minecraft = (json.get("platformDependencies") as? JsonObject)?.strings("PAPER") ?: return null
            val paper = (json.get("downloads") as? JsonObject)?.get("PAPER") as? JsonObject
            val info = paper?.get("fileInfo") as? JsonObject
            val file = paper?.string("downloadUrl")?.let { url ->
                File(url, info?.string("name") ?: return@let null, "SHA-256", info.string("sha256Hash") ?: return@let null)
            }
            return Release(version, channel.lowercase(), published, minecraft, listOf("paper", "spigot"), file, "$HANGAR_PAGE/versions/$version")
        }

        private fun JsonObject.string(name: String): String? =
            get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

        private fun JsonObject.instant(name: String): Instant? = string(name)?.let { runCatching { Instant.parse(it) }.getOrNull() }

        private fun JsonObject.strings(name: String): List<String>? =
            get(name)?.takeIf(JsonElement::isJsonArray)?.asJsonArray?.mapNotNull { it.takeIf { e -> e.isJsonPrimitive }?.asString }
    }
}

/** [newMajor] is only announced, never auto-updated to: it may need more than replacing the jar. */
class Updates(private val current: String, private val minecraft: String, private val loader: String, releases: List<Release>) {

    private val newestFirst = releases.filter { it.type == "release" && major(it.version) != null }
        .sortedWith { a, b -> compare(b.version, a.version) }

    val update: Release? = newestFirst.firstOrNull { major(it.version) == major(current) && fits(it) }
        ?.takeIf { isNewer(current, it.version) }

    val newMajor: Release? = major(current)?.let { running ->
        newestFirst.firstOrNull { (major(it.version) ?: 0) > running }
    }

    /** What `/skills update` stages: the newest release for this server, a new major version too. */
    val newest: Release? = newestFirst.firstOrNull(::fits)?.takeIf { isNewer(current, it.version) }

    private fun fits(release: Release) = minecraft in release.gameVersions && loader in release.loaders

    companion object {
        fun major(version: String): Int? = Regex("^(\\d{1,9})\\.\\d+").find(version)?.groupValues?.get(1)?.toInt()

        fun isNewer(current: String, candidate: String): Boolean = compare(candidate, current) > 0

        /** Semantic versions: a pre-release (`1.2.0-dev.5`) before its release, build metadata ignored. */
        fun compare(a: String, b: String): Int {
            fun split(v: String): Pair<List<String>, List<String>> {
                val core = v.substringBefore('+')
                val main = core.substringBefore('-')
                val pre = if ('-' in core) core.substringAfter('-').split('.') else emptyList()
                return main.split('.') to pre
            }
            fun part(x: String, y: String): Int {
                val nx = x.toLongOrNull()
                val ny = y.toLongOrNull()
                return when {
                    nx != null && ny != null -> nx.compareTo(ny)
                    nx != null -> -1
                    ny != null -> 1
                    else -> x.compareTo(y)
                }
            }
            val (am, ap) = split(a)
            val (bm, bp) = split(b)
            for (i in 0 until maxOf(am.size, bm.size)) {
                val c = part(am.getOrElse(i) { "0" }, bm.getOrElse(i) { "0" })
                if (c != 0) return c
            }
            if (ap.isEmpty() || bp.isEmpty()) return bp.size.coerceAtMost(1) - ap.size.coerceAtMost(1)
            for (i in 0 until maxOf(ap.size, bp.size)) {
                if (i >= ap.size) return -1
                if (i >= bp.size) return 1
                val c = part(ap[i], bp[i])
                if (c != 0) return c
            }
            return 0
        }
    }
}
