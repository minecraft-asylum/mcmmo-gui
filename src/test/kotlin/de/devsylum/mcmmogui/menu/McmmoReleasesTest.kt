package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.LinkageTest
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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

    /** As McmmoSource writes a skill in mcMMO's locale keys: `Mining`. */
    private fun capitalized(id: String) = id.lowercase().replaceFirstChar(Char::uppercaseChar)

    private val children = setOf("SALVAGE", "SMELTING")

    /**
     * McmmoSource, Words and the refusals: mcMMO's LocaleLoader falls back to en_US for any key a locale lacks. Written
     * out by hand, so a key the menu starts reading belongs here too. Overhaul.Name.<Skill>: McmmoSource.name on 2.2.
     */
    private val keys = listOf(
        "Profile.PendingLoad", "Commands.NoConsole", "Commands.XPGain.Child", "Effects.SubSkills.Overhaul",
        "Commands.Stats.Self.Overhaul", "JSON.Hover.Mystery", "Commands.Cooldowns.Row.Y", "Commands.Cooldowns.Row.N",
        "Commands.mcrank.Unranked", "Commands.DoesNotExist", "Commands.NotLoaded", "mcMMO.NoPermission", "Inspect.Offline",
        "Inspect.TooFar", "Overhaul.mcMMO.MmoInfo.Wiki", "JSON.Hover.Rank", "JSON.Hover.NextRank", "JSON.LevelRequirement",
        // McmmoExtras: the rarities, the perks' names
        "Fishing.SubSkill.TreasureHunter.Stat.Extra", "Perks.XP.Name", "Perks.Lucky.Name", "Perks.Cooldowns.Name", "Perks.ActivationTime.Name",
    )

    @Test
    fun `every key the menu reads is in each release's English locale`() {
        assertEquals(3, releases.size)
        for (release in releases) {
            val en = release.locale("en_US")
            val wanted = keys + release.skills.flatMap { id ->
                listOf("Overhaul.Name." + capitalized(id)) +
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

    /** McmmoSource.name's workaround for mcMMO 2.2, whose getLocalizedSkillName gives the chat headers' MINING. */
    @Test
    fun `the key McmmoSource names skills by on 2_2 is no all-capitals name`() {
        for (release in releases) {
            val en = release.locale("en_US")
            for (locale in listOf("en_US", "de")) {
                val words = release.locale(locale)
                for (id in release.skills) {
                    val name = words.getProperty("Overhaul.Name." + capitalized(id)) ?: en.getProperty("Overhaul.Name." + capitalized(id))
                    assertTrue(name != null && name.any(Char::isLowerCase), "mcMMO ${release.version} $locale $id: $name")
                }
            }
            assertEquals("Woodcutting", en.getProperty("Overhaul.Name.Woodcutting"), release.version)
            assertEquals("Bergbau", release.locale("de").getProperty("Overhaul.Name.Mining"), release.version)
        }
    }

    /** Extras.rarityNames reads the rarities' names and colours out of the drop-rate stat line, in every language mcMMO ships. */
    @Test
    fun `the rarities' names come out of every release's drop-rate line, in every language`() {
        for (release in releases) {
            val en = release.locale("en_US")
            for (name in de.devsylum.mcmmogui.text.Texts.BUNDLED) {
                val line = (runCatching { release.locale(name) }.getOrNull()?.getProperty(KEY) ?: en.getProperty(KEY))
                    .replace(Regex("&([0-9a-fk-orA-FK-OR])"), "§$1")
                // Null where a translation broke the line's shape (2.2.054's pt_BR): then the plugin's own words
                val names = Extras.rarityNames(line)
                assertTrue(names == null || names.all { it.first.isNotBlank() && '§' !in it.first && ':' !in it.first }, "mcMMO ${release.version} $name: $line")
                if (name == "de" || name == "en_US") assertNotNull(names, "mcMMO ${release.version} $name")
            }
            assertEquals(listOf("Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic"), Extras.rarityNames(en.getProperty(KEY).replace("&", "§"))!!.map { it.first })
        }
    }

    private companion object {
        const val KEY = "Fishing.SubSkill.TreasureHunter.Stat.Extra"
    }
}
