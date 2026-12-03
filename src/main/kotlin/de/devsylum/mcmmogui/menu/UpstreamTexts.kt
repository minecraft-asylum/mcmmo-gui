package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.McmmoVersion
import java.util.Locale
import java.util.Properties

/**
 * The texts of our pull requests on mcMMO that it hasn't shipped yet, for English and German: corrected and added skill
 * guides, ability descriptions, and the German names mcMMO has none of. Generated from the pull requests by
 * scripts/upstream-texts (see its README), into resources/upstream/locale_<language>.properties.
 *
 * A key shows ours only while mcMMO shows exactly its stock text for it: the text in mcMMO's own file that the pull
 * request replaces, or for German, where mcMMO has no German, its stock English; or nothing at all, where mcMMO has
 * no text for the key. So an admin's locale override wins (it differs from stock), and once mcMMO ships a pull request
 * its text differs from the old stock and ours is no longer shown, without a change here. Names come only where mcMMO
 * has none in the language, never in place of its own (the script leaves those out). Other languages are untouched.
 *
 * The data was checked against mcMMO 2.3 and is used only from 2.3.000 ([forMcmmo]).
 */
internal class UpstreamTexts(private val read: (String) -> Map<String, Text>, private val colors: (String) -> String) {

    /** [stock] null: mcMMO has no text for the key. Both as the file writes them (`&3`), [colors] makes them LocaleLoader's. */
    data class Text(val stock: String?, val ours: String)

    private class Formatted(val stock: String?, val ours: String)

    private val tables = java.util.concurrent.ConcurrentHashMap<String, Map<String, Formatted>>()

    /** What to show for [key] where mcMMO's LocaleLoader, set to [locale], gives [current]. */
    fun apply(locale: Locale, key: String, current: String): String {
        val language = language(locale) ?: return current
        val text = table(language)[key] ?: return current
        val stock = text.stock ?: "!$key!"
        return if (current == stock) text.ours else current
    }

    private fun table(language: String): Map<String, Formatted> = tables.computeIfAbsent(language) {
        read(it).mapValues { (_, text) -> Formatted(text.stock?.let(colors), colors(text.ours)) }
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

        private const val OURS = "ours."
        private const val STOCK = "stock."
    }
}
