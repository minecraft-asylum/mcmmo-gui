package de.devsylum.mcmmogui.update

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant

data class Release(
    val version: String,
    // release, beta or alpha
    val type: String,
    val published: Instant,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val file: File?,
) {
    data class File(val url: String, val filename: String, val sha512: String)

    val page: String get() = "$PROJECT_PAGE/version/$version"

    companion object {
        const val PROJECT = "mcmmo-gui"
        const val PROJECT_PAGE = "https://modrinth.com/plugin/$PROJECT"

        /** Where an admin is sent when the check can't reach Modrinth. SpigotMC until Modrinth lists the project. */
        const val DOWNLOAD_PAGE = "https://www.spigotmc.org/resources/mcmmo-gui.141036/"

        /** Entries missing a field are left out; null for a body that is no list. */
        fun parseList(body: String): List<Release>? {
            val json = try {
                JsonParser.parseString(body)
            } catch (_: Exception) {
                return null
            }
            if (!json.isJsonArray) return null
            return json.asJsonArray.mapNotNull { (it as? JsonObject)?.let(::parse) }
        }

        private fun parse(json: JsonObject): Release? {
            val version = json.string("version_number") ?: return null
            val type = json.string("version_type") ?: return null
            val published = json.string("date_published")?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
            return Release(version, type, published, json.strings("game_versions") ?: return null, json.strings("loaders") ?: return null, primary(json))
        }

        // Modrinth takes the first file as the primary one when none is marked
        private fun primary(json: JsonObject): File? {
            val files = json.get("files")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
            val parsed = files.mapNotNull { element ->
                val file = element as? JsonObject ?: return@mapNotNull null
                val url = file.string("url") ?: return@mapNotNull null
                val name = file.string("filename") ?: return@mapNotNull null
                val sha512 = (file.get("hashes") as? JsonObject)?.string("sha512") ?: return@mapNotNull null
                (file.get("primary")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) to File(url, name, sha512)
            }
            return (parsed.firstOrNull { it.first } ?: parsed.firstOrNull())?.second
        }

        private fun JsonObject.string(name: String): String? =
            get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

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
