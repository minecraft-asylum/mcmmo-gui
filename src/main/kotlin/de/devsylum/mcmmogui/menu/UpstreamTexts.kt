package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.McmmoVersion
import java.util.Locale
import java.util.Properties

/**
 * The texts of our pull requests on mcMMO that it hasn't shipped yet, for English and German: corrected and added skill
 * guides, ability descriptions, and the German names and stat labels mcMMO has none of. Generated from the pull requests
 * by scripts/upstream-texts (see its README), into resources/upstream/locale_<language>.properties.
 *
 * A key shows ours only while mcMMO shows exactly its stock text for it: the text in mcMMO's own file that the pull
 * request replaces, or for German, where mcMMO has no German, its stock English; or nothing at all, where mcMMO has
 * no text for the key. So an admin's locale override wins (it differs from stock), and once mcMMO ships a pull request
 * its text differs from the old stock and ours is no longer shown, without a change here. Names and stat labels come
 * only where mcMMO has none in the language, never in place of its own (the script leaves those out). Other languages
 * are untouched.
 *
 * A guide is decided as a whole ([guide]): its sections follow on from each other, so ours are shown only while every
 * section of it we have is stock, and an admin's override of one section, or a mcMMO that shipped part of it, keeps the
 * whole guide as mcMMO shows it.
 *
 * The data was checked against mcMMO 2.3 and is used only from 2.3.000 ([forMcmmo]).
 */
internal class UpstreamTexts(private val read: (String) -> Map<String, Text>, private val colors: (String) -> String) {

    /** [stock] null: mcMMO has no text for the key. Both as the file writes them (`&3`), [colors] makes them LocaleLoader's. */
    data class Text(val stock: String?, val ours: String)

    /** As LocaleLoader gives them: [stock] is `!key!` where mcMMO has no text. */
    private class Formatted(val stock: String, val ours: String)

    /** A stat label or line: [pattern] finds mcMMO's stock text at the start of one of its stat lines. */
    private class Stat(val key: String, val text: Formatted, val pattern: Regex)

    private class Table(
        val texts: Map<String, Formatted>,
        /** By skill as the keys write it (`Mining`): its guide's sections. */
        val guides: Map<String, Map<String, Formatted>>,
        /** By skill: its stat labels and lines, the longest stock text first, so a line takes the one that fits best. */
        val stats: Map<String, List<Stat>>,
    )

    private val tables = java.util.concurrent.ConcurrentHashMap<String, Table>()

    /** What to show for [key] where mcMMO's LocaleLoader, set to [locale], gives [current]. Not for guide sections: [guide]. */
    fun apply(locale: Locale, key: String, current: String): String {
        val text = table(locale)?.texts?.get(key) ?: return current
        return if (current == text.stock) text.ours else current
    }

    /**
     * Ours for the sections of [skill]'s guide (`Guides.Mining.Section.0` → text), if mcMMO shows stock for every
     * section of it we have; else none, and the guide is mcMMO's as it stands. [current] is LocaleLoader's text for a key.
     */
    fun guide(locale: Locale, skill: String, current: (String) -> String): Map<String, String> {
        val sections = table(locale)?.guides?.get(skill) ?: return emptyMap()
        // Sections mcMMO has first: a guide it or an admin changed is settled before reading the keys mcMMO lacks, each
        // of which it warns about once
        val changed = sections.entries.sortedBy { it.value.stock.startsWith("!") }.any { (key, text) -> current(key) != text.stock }
        return if (changed) emptyMap() else sections.mapValues { it.value.ours }
    }

    /**
     * [lines], mcMMO's stat lines for [skill] (`Mining`), with our label or line in place of its stock text, for each
     * key mcMMO shows stock for. mcMMO writes a label into its template (`&3{0}: &a{1}`) and a whole line with its
     * values, so the stock text is found at the start of a line, after its colour codes, and the values it held are
     * carried over into ours.
     */
    fun stats(locale: Locale, skill: String, lines: List<String>, current: (String) -> String): List<String> {
        val stats = table(locale)?.stats?.get(skill)?.filter { current(it.key) == it.text.stock }.orEmpty()
        if (stats.isEmpty()) return lines
        return lines.map { line ->
            stats.firstNotNullOfOrNull { stat ->
                stat.pattern.find(line)?.let { match ->
                    val values = match.groupValues.drop(2)
                    val ours = PLACEHOLDER.replace(stat.text.ours) { values.getOrNull(stat.args(it)) ?: it.value }
                    match.groupValues[1] + ours + line.substring(match.range.last + 1)
                }
            } ?: line
        }
    }

    /** Which of the pattern's values a placeholder of ours takes: the n-th placeholder of the stock text. */
    private fun Stat.args(placeholder: MatchResult): Int =
        PLACEHOLDER.findAll(text.stock).map { it.groupValues[1] }.indexOf(placeholder.groupValues[1])

    private fun table(locale: Locale): Table? = language(locale)?.let { language -> tables.computeIfAbsent(language, ::load) }

    private fun load(language: String): Table {
        val texts = read(language).mapValues { (key, text) -> Formatted(text.stock?.let(colors) ?: "!$key!", colors(text.ours)) }
        val guides = texts.filterKeys { GUIDE.matches(it) }.entries.groupBy({ it.key.split('.')[1] }, { it.key to it.value })
            .mapValues { (_, sections) -> sections.toMap() }
        val stats = texts.filterKeys { STAT.matches(it) }.filterValues { !it.stock.startsWith("!") }
            .map { (key, text) -> Stat(key, text, pattern(text.stock)) }
            .sortedByDescending { it.text.stock.length }
            .groupBy { it.key.substringBefore('.') }
        return Table(texts.filterKeys { !GUIDE.matches(it) && !STAT.matches(it) }, guides, stats)
    }

    companion object {
        /**
         * Null before mcMMO 2.3.000: the texts were checked against 2.3's code, and on 2.2 a guide can read the same
         * word for word and still describe other mechanics.
         */
        fun forMcmmo(version: String, colors: (String) -> String): UpstreamTexts? =
            if (McmmoVersion.atLeast(version, SINCE)) UpstreamTexts(::bundled, colors) else null

        const val SINCE = "2.3.000"

        /** By the bundle mcMMO loaded (LocaleLoader.getCurrentLocale): de_DE's is `de`, en_US's `en_US`. */
        fun language(locale: Locale): String? = when (locale.language) {
            "en" -> "en_US"
            "de" -> "de"
            else -> null
        }

        val LANGUAGES = listOf("en_US", "de")

        /** The bundled table for [language]: key → stock and ours. */
        fun bundled(language: String): Map<String, Text> {
            val properties = Properties()
            UpstreamTexts::class.java.getResourceAsStream("/upstream/locale_$language.properties")?.reader(Charsets.UTF_8)?.use(properties::load)
                ?: return emptyMap()
            return properties.stringPropertyNames().filter { it.startsWith(OURS) }.associate { name ->
                val key = name.removePrefix(OURS)
                key to Text(properties.getProperty(STOCK + key), properties.getProperty(name))
            }
        }

        private val GUIDE = Regex("Guides\\.[A-Za-z]+\\.Section\\.\\d+")
        private val STAT = Regex("[A-Za-z]+\\.SubSkill\\.[A-Za-z]+\\.Stat(\\.[A-Za-z0-9]+)?")
        private val PLACEHOLDER = Regex("\\{(\\d+)}")

        /**
         * Finds [stock] at the start of a stat line, after the colour codes before it (group 1); a placeholder's value
         * in the groups after. A placeholder at the end takes the rest of the line, where mcMMO may append a bonus.
         * Without one, no word may follow, so a label isn't found inside a longer one.
         */
        fun pattern(stock: String): Regex {
            val out = StringBuilder("^((?:§(?i:[0-9a-fk-orx]))*)")
            var last = 0
            for (match in PLACEHOLDER.findAll(stock)) {
                out.append(Regex.escape(stock.substring(last, match.range.first)))
                out.append(if (match.range.last == stock.lastIndex) "(.*)" else "(.*?)")
                last = match.range.last + 1
            }
            if (last < stock.length) out.append(Regex.escape(stock.substring(last))).append("(?!\\s*[\\p{L}\\p{N}])")
            return Regex(out.toString())
        }

        private const val OURS = "ours."
        private const val STOCK = "stock."
    }
}
