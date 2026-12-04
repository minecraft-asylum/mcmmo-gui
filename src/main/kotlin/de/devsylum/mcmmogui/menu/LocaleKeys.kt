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
 * key it has nowhere, LocaleLoader logs "Could not find locale string: <key>" in the console, once per key until the
 * locale is reloaded (2.3.000 to 2.3.002, and mcMMO's master). Keys containing "Guides" are exempt there, so the guide
 * sections the pull requests' texts (UpstreamTexts) add don't warn today; the keys that would are the others the tables
 * make the menus read, their stat lines, where the data was taken from another release than the one running (a stat
 * line a later mcMMO added, read on an earlier one). McmmoSource reads those keys through [read], which answers a key
 * mcMMO lacks as LocaleLoader would, `!key!`, without asking it; it checks guide sections too, so a mcMMO that drops
 * the exemption stays silent.
 *
 * LocaleLoader.getRawString looks, in this order, in the admin's locale_override.properties in mcMMO's locales
 * directory, in the bundle of mcMMO's locale, and in its English bundle. The bundles here are mcMMO's own, loaded from
 * its jar ([bundle]), so a later mcMMO that has the key is asked, and its text wins as before. The override file is
 * read as mcMMO reads it (UTF-8, none where it can't be read), so a key only an admin's override has is asked too, and
 * their text still wins.
 *
 * mcMMO reads the override file when it first loads its locale (on its own start, at the latest when McmmoSource asks
 * for its locale on enable) and again on /mcreloadlocale, which bumps LocaleLoader.getLocaleGeneration ([generation]).
 * This reads it on [load], which McmmoSource calls right after that first load, and again when the generation has changed, at the next [has]: so an admin who edits the file
 * after a reload and opens a menu before reloading again is ahead of mcMMO by that edit, a key only the edit added
 * can cost one console warning, and one it removed shows as missing until the next reload. Where the generation is
 * missing (no release from 2.3.000 on lacks it), the file's time and size decide when to read it again.
 */
internal class LocaleKeys(
    private val bundle: (Locale) -> ResourceBundle?,
    private val overrideFile: () -> Path,
    private val generation: () -> Int?,
    /** Told when a check fails; [read] then asks, as without this class. */
    private val failed: (Throwable) -> Unit = {},
) {
    private class Override(val version: Any, val bundle: ResourceBundle?)

    @Volatile
    private var override: Override? = null

    /** Whether LocaleLoader, set to [locale], has a text for [key]. */
    fun has(locale: Locale, key: String): Boolean =
        override()?.containsKey(key) == true || bundle(locale)?.containsKey(key) == true || bundle(Locale.US)?.containsKey(key) == true

    /**
     * [ask]'s text for [key] (LocaleLoader.getString) where LocaleLoader, set to [locale], has one; else `!key!`, its
     * answer for a key it lacks, without asking it. Where the check fails, [ask].
     */
    fun read(locale: Locale, key: String, ask: (String) -> String): String {
        val has = try {
            has(locale, key)
        } catch (e: Exception) {
            failed(e)
            true
        } catch (e: LinkageError) {
            failed(e)
            true
        }
        return if (has) ask(key) else "!$key!"
    }

    /** Reads the override file now, as mcMMO has it: call it once mcMMO has loaded its locale. */
    fun load() {
        override()
    }

    private fun override(): ResourceBundle? {
        val generation = generation()
        // The same generation: mcMMO hasn't read the file again, so neither does this, nor look at it
        if (generation != null) override?.takeIf { it.version == generation }?.let { return it.bundle }
        val file = overrideFile()
        val exists = Files.isRegularFile(file)
        val version: Any = generation ?: if (exists) Files.getLastModifiedTime(file) to Files.size(file) else NONE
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
