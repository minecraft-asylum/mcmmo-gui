package de.devsylum.mcmmogui.text

import java.io.File
import java.text.MessageFormat
import java.util.Locale
import java.util.Properties

/** Looked up in the server's override file, the bundled locale, English, then the key itself. */
class Texts(
    val locale: Locale,
    private val layers: List<Properties>,
    /** "de" for de_DE, "en_US" where the language isn't bundled. */
    val resolved: String = "en_US",
) {
    fun get(key: String, vararg args: Any): String {
        val template = find(key) ?: return key
        if (args.isEmpty()) return template
        // Numbers come as strings, already in the locale's format
        return MessageFormat(template.replace("'", "''"), locale).format(args)
    }

    /** As written, null where no layer has [key]. */
    fun find(key: String): String? = layers.firstNotNullOfOrNull { it.getProperty(key) }

    companion object {
        /** The ones mcMMO 2.3 bundles. */
        val BUNDLED = listOf(
            "cs_CZ", "cy", "da", "de", "en_US", "es", "fi", "fr", "hu_HU", "it", "ja_JP", "ko", "lt_LT", "nl", "pl",
            "pt_BR", "ru", "sv", "th_TH", "zh_CN", "zh_TW",
        )

        const val OVERRIDE = "locale_override.properties"

        @Volatile
        var current: Texts = load(Locale.US)

        fun load(locale: Locale, override: File? = null): Texts {
            val layers = mutableListOf<Properties>()
            override?.takeIf { it.isFile }?.let { file -> layers += Properties().apply { file.reader(Charsets.UTF_8).use { load(it) } } }
            var resolved: String? = null
            for (name in candidates(locale)) bundled(name)?.let { layers += it; resolved = resolved ?: name }
            bundled("en_US")?.let { layers += it }
            return Texts(locale, layers, resolved ?: "en_US")
        }

        /** `de_DE` → `de_DE`, `de`; `pt_BR` → `pt_BR`, `pt`. */
        internal fun candidates(locale: Locale): List<String> = listOfNotNull(
            locale.language.takeIf { locale.country.isNotEmpty() }?.let { "${it}_${locale.country}" },
            locale.language.ifEmpty { null },
        ).distinct()

        /** As mcMMO's General.Locale is written: "de_DE". */
        fun parse(code: String): Locale {
            val parts = code.trim().split('_', '-')
            return when (parts.size) {
                1 -> Locale.of(parts[0].lowercase(Locale.ROOT))
                else -> Locale.of(parts[0].lowercase(Locale.ROOT), parts[1].uppercase(Locale.ROOT))
            }
        }

        private fun bundled(name: String): Properties? =
            Texts::class.java.getResourceAsStream("/locales/locale_$name.properties")?.reader(Charsets.UTF_8)?.use { reader ->
                Properties().apply { load(reader) }
            }
    }
}
