package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.LinkageTest
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the menu reads from mcMMO's locale, in each release build.gradle.kts links against (2.2.040, 2.2.054, 2.3.002). */
class McmmoReleasesTest {

    private class Release(val version: String, path: String) {
        private val loader = LinkageTest.loader(path)

        fun locale(name: String): Properties = Properties().apply {
            checkNotNull(loader.getResourceAsStream("com/gmail/nossr50/locale/locale_$name.properties")) { "mcMMO $version has no locale_$name" }
                .reader(Charsets.UTF_8).use { load(it) }
        }

        /** Its PrimarySkillType's constants, without running the enum's initializer. */
        val skills: List<String> = Class.forName("com.gmail.nossr50.datatypes.skills.PrimarySkillType", false, loader)
            .fields.filter { it.isEnumConstant }.map { it.name }
    }

    private val releases = LinkageTest.mcmmo().map { (version, path) -> Release(version, path) }

    private fun capitalized(id: String) = SkillNames.capitalized(id)

    private val children = setOf("SALVAGE", "SMELTING")

    /**
     * McmmoSource, Words and the refusals: mcMMO's LocaleLoader falls back to en_US for any key a locale lacks. Written
     * out by hand, so a key the menu starts reading belongs here too.
     */
    private val keys = listOf(
        "Profile.PendingLoad", "Commands.NoConsole", "Commands.XPGain.Child", "Effects.SubSkills.Overhaul",
        "Commands.Stats.Self.Overhaul", "JSON.Hover.Mystery", "Commands.Cooldowns.Row.Y", "Commands.Cooldowns.Row.N",
        "Commands.mcrank.Unranked", "Commands.DoesNotExist", "Commands.NotLoaded", "mcMMO.NoPermission", "Inspect.Offline",
        "Inspect.TooFar", "Overhaul.mcMMO.MmoInfo.Wiki", "JSON.Hover.Rank", "JSON.Hover.NextRank", "JSON.LevelRequirement",
    )

    @Test
    fun `every key the menu reads is in each release's English locale`() {
        assertEquals(3, releases.size)
        for (release in releases) {
            val en = release.locale("en_US")
            val wanted = keys + release.skills.flatMap { id ->
                listOf(SkillNames.shownKey(id), SkillNames.headerKey(id)) +
                    if (id in children) emptyList() else listOf("Commands.XPGain." + capitalized(id))
            }
            assertEquals(emptyList(), wanted.filterNot(en::containsKey), "mcMMO ${release.version}")
        }
    }

    @Test
    fun `Spears from 2_2_046, Maces in all of them`() {
        for (release in releases) {
            assertTrue("MACES" in release.skills, release.version)
            assertEquals(release.version >= "2.2.046", "SPEARS" in release.skills, release.version)
        }
    }

    @Test
    fun `skills are named as mcMMO 2_3 names them, not in 2_2's capitals`() {
        for (release in releases) {
            for (locale in listOf("en_US", "de")) {
                val en = release.locale("en_US")
                val words = release.locale(locale)
                fun get(key: String) = words.getProperty(key) ?: en.getProperty(key) ?: "!$key!"
                for (id in release.skills) {
                    val name = SkillNames.name(id, ::get)
                    assertTrue(name.any(Char::isLowerCase) && !name.startsWith("!"), "mcMMO ${release.version} $locale $id: $name")
                }
            }
            val en = release.locale("en_US")
            fun get(key: String) = en.getProperty(key) ?: "!$key!"
            assertEquals("Mining", SkillNames.name("MINING", ::get), release.version)
            assertEquals("Woodcutting", SkillNames.name("WOODCUTTING", ::get), release.version)
            // What 2.2's getLocalizedSkillName returns
            assertEquals("MINING", get(SkillNames.headerKey("MINING")), release.version)
        }
        // mcMMO's LocaleLoader answers a missing key as !key!
        assertEquals("Mining", SkillNames.name("MINING") { "!$it!" })
    }

    @Test
    fun `a skill is matched by its enum name and the locale's names, anything else by none`() {
        for (release in releases) {
            val en = release.locale("en_US")
            for (locale in listOf("en_US", "de")) {
                val words = release.locale(locale)
                fun word(key: String) = words.getProperty(key) ?: en.getProperty(key) ?: "!$key!"
                fun match(typed: String) = SkillNames.match(typed, release.skills, ::word)
                assertEquals("MINING", match("mining"), "${release.version} $locale")
                assertEquals("MINING", match("MINING"), "${release.version} $locale")
                assertEquals("WOODCUTTING", match(word("Overhaul.Name.Woodcutting")), "${release.version} $locale")
                assertEquals("WOODCUTTING", match(word("Woodcutting.SkillName")), "${release.version} $locale")
                assertNull(match("NoSuchPlayerXyz"), "${release.version} $locale")
                assertNull(match("all"), "${release.version} $locale")
                assertNull(SkillNames.match("mining", release.skills - "MINING", ::word), "${release.version} $locale: a skill not run")
            }
            val de = release.locale("de")
            assertEquals("Bergbau", de.getProperty("Overhaul.Name.Mining"), release.version)
        }
    }
}
