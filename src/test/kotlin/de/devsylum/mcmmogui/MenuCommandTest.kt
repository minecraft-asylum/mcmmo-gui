package de.devsylum.mcmmogui

import org.bukkit.Server
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.SimpleCommandMap
import org.bukkit.plugin.PluginDescriptionFile
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** plugin.yml's command in Bukkit's own command map (Spigot 1.21.6's SimpleCommandMap), next to other plugins'. */
class MenuCommandTest {

    private class Named(name: String, aliases: List<String> = emptyList()) : Command(name, "", "/$name", aliases) {
        override fun execute(sender: CommandSender, label: String, args: Array<out String>) = true
    }

    private val description = checkNotNull(javaClass.getResourceAsStream("/plugin.yml")) { "no plugin.yml on the test classpath" }
        .use { PluginDescriptionFile(it) }

    @Suppress("UNCHECKED_CAST")
    private val aliases = description.commands.getValue(MenuCommand.NAME)["aliases"] as List<String>

    private fun menu() = Named(MenuCommand.NAME, aliases)

    private fun map() = SimpleCommandMap(
        Proxy.newProxyInstance(Server::class.java.classLoader, arrayOf(Server::class.java)) { _, method, _ -> error("asked the server: ${method.name}") } as Server,
    )

    @Test
    fun `plugin yml declares skills, with mcgui and skill`() {
        assertEquals("skills", MenuCommand.NAME)
        assertEquals(listOf("mcgui", "skill"), aliases)
        assertEquals(MenuCommand.PERMISSION, description.commands.getValue(MenuCommand.NAME)["permission"])
    }

    @Test
    fun `alone, every name opens the menu, namespaced too`() {
        val map = map()
        val menu = menu()
        map.register("mcmmo-gui", menu)
        for (label in listOf("skills", "mcgui", "skill", "mcmmo-gui:skills", "mcmmo-gui:mcgui", "mcmmo-gui:skill")) {
            assertSame(menu, map.getCommand(label), label)
        }
    }

    @Test
    fun `another plugin's own skills command keeps it, mcgui and the namespace still work`() {
        val map = map()
        // Another plugin registered /skills first
        val other = Named("skills", listOf("sk", "skill"))
        map.register("otherplugin", other)
        val menu = menu()
        map.register("mcmmo-gui", menu)

        assertSame(other, map.getCommand("skills"))
        assertSame(other, map.getCommand("skill"))
        for (label in listOf("mcgui", "mcmmo-gui:skills", "mcmmo-gui:mcgui", "mcmmo-gui:skill")) {
            assertSame(menu, map.getCommand(label), label)
        }
    }

    @Test
    fun `another plugin's alias gives way to the menu's own name`() {
        val map = map()
        val other = Named("levels", listOf("skills"))
        map.register("other", other)
        val menu = menu()
        map.register("mcmmo-gui", menu)

        assertSame(menu, map.getCommand("skills"))
        assertSame(other, map.getCommand("other:skills"))
    }

    @Test
    fun `settings is the one keyword, English and before any name, Back where the menu would go`() {
        assertEquals(de.devsylum.mcmmogui.menu.Nav.Preferences(de.devsylum.mcmmogui.menu.Nav.Overview), MenuCommand.keyword("settings"))
        assertEquals(null, MenuCommand.keyword("treasures"))
        assertEquals(null, MenuCommand.keyword("einstellungen"))
        assertEquals(null, MenuCommand.keyword("boosts"))
        assertEquals(listOf("settings"), MenuCommand.KEYWORDS)
    }

    private val skills = mapOf("mining" to "MINING", "bergbau" to "MINING", "salvage" to "SALVAGE")
    private fun route(vararg args: String) = MenuCommand.route(
        args.toList(), { skills[it.lowercase()] }, { skills[it.lowercase()]?.takeUnless { s -> s == "SALVAGE" } },
    )
    private fun open(nav: de.devsylum.mcmmogui.menu.Nav) = MenuCommand.Route.Open(nav)
    private val overview = de.devsylum.mcmmogui.menu.Nav.Overview

    @Test
    fun `a player only after inspect, so a mistyped skill is no skill rather than nobody found`() {
        assertEquals(open(overview), route())
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Skill("MINING")), route("Bergbau"))
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Player("Notch", overview)), route("inspect", "Notch"))
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Player("Notch", overview)), route("INSPECT", "Notch", "extra"))
        assertEquals(MenuCommand.Route.NoPlayer, route("inspect"))
        assertEquals(MenuCommand.Route.NotASkill, route("minig"))
        assertEquals(MenuCommand.Route.NotASkill, route("Notch"))
        assertEquals(MenuCommand.Route.NotASkill, route("treasures"))
        // A player named like a keyword or a skill is reached all the same
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Player("Settings", overview)), route("inspect", "Settings"))
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Player("Mining", overview)), route("inspect", "Mining"))
    }

    @Test
    fun `top with an optional skill, a skill without a leaderboard is the power level's`() {
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Top(null, overview)), route("top"))
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Top("MINING", overview)), route("top", "mining"))
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Top(null, overview)), route("top", "salvage"))
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Preferences(overview)), route("settings"))
    }

    @Test
    fun `party opens the party screens only where they are on for the player, else it is no skill`() {
        fun route(party: Boolean, vararg args: String) = MenuCommand.route(args.toList(), { skills[it.lowercase()] }, { skills[it.lowercase()] }, party)
        assertEquals(open(de.devsylum.mcmmogui.menu.PartyNav.Home()), route(true, "party"))
        assertEquals(open(de.devsylum.mcmmogui.menu.PartyNav.Home()), route(true, "PARTY"))
        assertEquals(MenuCommand.Route.NotASkill, route(false, "party"))
        // A player named Party is reached all the same
        assertEquals(open(de.devsylum.mcmmogui.menu.Nav.Player("Party", overview)), route(true, "inspect", "Party"))
    }
}
