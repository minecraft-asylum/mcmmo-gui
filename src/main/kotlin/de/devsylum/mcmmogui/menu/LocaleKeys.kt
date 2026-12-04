package de.devsylum.mcmmogui.menu

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.MissingResourceException
import java.util.PropertyResourceBundle
import java.util.ResourceBundle

/**
 * Whether mcMMO has a text for a locale key, decided where its LocaleLoader looks, without asking LocaleLoader: for a
 * key it has nowhere, LocaleLoader logs "Could not find locale string: <key>" in the console (2.3.000 to 2.3.002, guide
 * sections excepted), once per key until the locale is reloaded. The pull requests' texts (UpstreamTexts) bring keys
 * mcMMO may lack: guide sections it doesn't have, and keys of other releases than the one they were checked against.
 * McmmoSource asks [has] first, and answers a key mcMMO lacks as LocaleLoader would, `!key!`, without asking it.
 *
 * LocaleLoader.getRawString looks, in this order, in the admin's locale_override.properties in mcMMO's locales
 * directory, in the bundle of mcMMO's locale, and in its English bundle. The bundles here are mcMMO's own, loaded from
 * its jar ([bundle]), so a later mcMMO that has the key is asked, and its text wins as before. The override file is
 * read as mcMMO reads it, so a key only an admin's override has is asked too, and their text still wins. It is read
 * again when [generation] changes: LocaleLoader.getLocaleGeneration, which mcMMO bumps whenever it reads the file
 * again (/mcreloadlocale), so both read the same file; where that is missing, the file's time and size.
 */
internal class LocaleKeys(
    private val bundle: (Locale) -> ResourceBundle?,
    private val overrideFile: () -> Path,
    private val generation: () -> Int?,
) {
    private class Override(val version: Any, val bundle: ResourceBundle?)

    @Volatile
    private var override: Override? = null

    /** Whether LocaleLoader, set to [locale], has a text for [key]. */
    fun has(locale: Locale, key: String): Boolean =
        override()?.containsKey(key) == true || bundle(locale)?.containsKey(key) == true || bundle(Locale.US)?.containsKey(key) == true

    private fun override(): ResourceBundle? {
        val file = overrideFile()
        val exists = Files.isRegularFile(file)
        val version: Any = generation() ?: if (exists) Files.getLastModifiedTime(file) to Files.size(file) else NONE
        override?.takeIf { it.version == version }?.let { return it.bundle }
        // As LocaleLoader: UTF-8, and none where it can't be read
        val bundle = if (!exists) null else try {
            Files.newBufferedReader(file).use(::PropertyResourceBundle)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        override = Override(version, bundle)
        return bundle
    }

    companion object {
        /** LocaleLoader.BUNDLE_ROOT and OVERRIDE_FILE_NAME. */
        const val BUNDLE = "com.gmail.nossr50.locale.locale"
        const val OVERRIDE_FILE = "locale_override.properties"

        private const val NONE = "none"

        /** mcMMO's bundles, as LocaleLoader's ResourceBundle.getBundle(BUNDLE, locale) finds them in [loader], mcMMO's. */
        fun bundles(loader: ClassLoader): (Locale) -> ResourceBundle? = { locale ->
            try {
                ResourceBundle.getBundle(BUNDLE, locale, loader)
            } catch (_: MissingResourceException) {
                null
            }
        }
    }
}
