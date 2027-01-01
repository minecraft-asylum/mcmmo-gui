package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.locale.LocaleLoader
import com.gmail.nossr50.mcMMO
import java.nio.file.Paths
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

/**
 * mcMMO's locale texts, as the menus show them: the only reader of LocaleLoader for them. Each answer is LocaleLoader's
 * (§ codes, `!key!` for a key it lacks), with our pull requests' texts already in place where they apply:
 *
 * - ours only where mcMMO shows its stock text, so an admin's override wins, and a mcMMO that shipped the text too
 *   ([UpstreamTexts]); a guide is decided as a whole ([guideSections]);
 * - only in the languages that have a table (UpstreamTexts.LANGUAGES), and only from mcMMO 2.3.000
 *   ([UpstreamTexts.forMcmmo]); names only where mcMMO has none, which the data decides;
 * - a key the pull requests make the menus read that mcMMO has nowhere is answered `!key!` without asking LocaleLoader,
 *   which would warn in the console ([LocaleKeys]).
 *
 * On mcMMO 2.2 [upstream] and the keys are null, and every read is LocaleLoader's.
 */
internal class McmmoLocale(
    private val upstream: UpstreamTexts?,
    /** Builds the [LocaleKeys], given what to tell when a check fails; null on 2.2. */
    localeKeys: (failed: (Throwable) -> Unit) -> LocaleKeys?,
    /** LocaleLoader.getString: its one-argument overload where there are no arguments. */
    private val getString: (String, Array<out Any>) -> String,
    /** LocaleLoader.getCurrentLocale, which loads mcMMO's locale where nothing has yet. */
    private val currentLocale: () -> Locale,
    private val logger: Logger,
) {
    /** What [optional] has said it goes without, each once; before [keys], which uses it while it is set up. */
    private val broken = ConcurrentHashMap.newKeySet<String>()

    /** Which keys mcMMO has a text for, so that the pull requests' keys it lacks are never asked for ([mcmmoText]). */
    private val keys: LocaleKeys? = localeKeys(::keysFailed)?.also { keys ->
        // The override file as mcMMO read it: getCurrentLocale loads mcMMO's locale where nothing has yet
        optional(LOCALE_KEYS, Unit) {
            val _ = currentLocale()
            keys.load()
        }
    }

    /** Whether the menus may show names mcMMO doesn't have (ours), which a typed skill name should match too. */
    val showsOurs: Boolean get() = upstream != null

    /** LocaleLoader.getString, as it stands: for texts the pull requests have none of. */
    fun raw(key: String, vararg args: Any): String = getString(key, args)

    /**
     * LocaleLoader.getString, or our pull request's text while mcMMO shows its stock one. Only a text without
     * arguments is replaced: every such key of ours is read without (Commands.XPGain.<Skill>).
     */
    fun text(key: String, vararg args: Any): String =
        if (args.isEmpty()) named(key, getString(key, args)) else getString(key, args)

    /** [mcmmos], mcMMO's text for [key] as its own API gives it (a name or a description), or ours in its place. */
    fun named(key: String, mcmmos: String): String {
        val texts = upstream ?: return mcmmos
        return optional("locale for the pull requests' texts", mcmmos) { texts.apply(currentLocale(), key, mcmmos) }
    }

    /** [lines], mcMMO's stat lines for [skill] (`Mining`), with our labels and lines where mcMMO's are stock. */
    fun stats(skill: String, lines: List<String>): List<String> {
        val texts = upstream ?: return lines
        return optional("locale for the pull requests' stat lines", lines) { texts.stats(currentLocale(), skill, lines, ::mcmmoText) }
    }

    /**
     * [skill]'s (`Mining`) guide sections, as SkillGuideCommand reads them: up to the first missing one. Our pull
     * request's guide, while mcMMO shows its stock text for every section of it (UpstreamTexts.guide).
     */
    fun guideSections(skill: String): List<String> {
        val ours = upstream?.let { texts ->
            optional("locale for the pull requests' guides", emptyMap()) { texts.guide(currentLocale(), skill, ::mcmmoText) }
        }.orEmpty()
        val sections = mutableListOf<String>()
        for (i in 0 until MAX_GUIDE_SECTIONS) {
            val key = "Guides.$skill.Section.$i"
            val section = ours[key] ?: mcmmoText(key)
            if (section.startsWith("!")) break
            sections += section
        }
        return sections
    }

    /**
     * LocaleLoader.getString for a key the pull requests' texts make the menus read, where mcMMO has a text for it; else
     * `!key!`, as LocaleLoader answers, without asking it, as it would warn in the console (LocaleKeys). On mcMMO 2.2,
     * and if LocaleKeys fails, LocaleLoader is asked.
     */
    private fun mcmmoText(key: String): String {
        val keys = keys ?: return getString(key, NO_ARGS)
        return keys.read(currentLocale(), key) { getString(it, NO_ARGS) }
    }

    private fun keysFailed(e: Throwable) {
        if (broken.add(LOCALE_KEYS)) logger.warning("Could not read mcMMO's $LOCALE_KEYS, going without: $e")
    }

    /** For what only decorates a screen: [fallback] if a change in mcMMO broke [read], logged once per [what]. */
    private fun <T> optional(what: String, fallback: T, read: () -> T): T = try {
        read()
    } catch (e: Exception) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    } catch (e: LinkageError) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    }

    companion object {
        private const val MAX_GUIDE_SECTIONS = 10
        private const val LOCALE_KEYS = "locale keys"
        private val NO_ARGS = emptyArray<Any>()

        /** mcMMO's LocaleLoader, its bundles, its locales directory and its locale generation; reads the override file now. */
        fun forMcmmo(version: String, logger: Logger): McmmoLocale {
            val upstream = UpstreamTexts.forMcmmo(version, LocaleLoader::addColors)
            return McmmoLocale(
                upstream,
                localeKeys = { failed ->
                    upstream?.let {
                        val generation = if (McmmoMembers.LOCALE_GENERATION.expectedIn(version)) McmmoMembers.method(McmmoMembers.LOCALE_GENERATION) else null
                        LocaleKeys(
                            LocaleKeys.bundles(mcMMO::class.java.classLoader),
                            // Where LocaleLoader reads it: the directory ends in a separator
                            { Paths.get(mcMMO.getLocalesDirectory() + LocaleKeys.OVERRIDE_FILE) },
                            { generation?.invokeWithArguments() as Int? },
                            failed,
                        )
                    }
                },
                getString = { key, args -> if (args.isEmpty()) LocaleLoader.getString(key) else LocaleLoader.getString(key, *args) },
                currentLocale = LocaleLoader::getCurrentLocale,
                logger = logger,
            )
        }
    }
}
