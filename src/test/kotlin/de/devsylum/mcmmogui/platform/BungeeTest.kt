package de.devsylum.mcmmogui.platform

import com.google.gson.JsonParser
import de.devsylum.mcmmogui.menu.Board
import de.devsylum.mcmmogui.menu.Boards
import de.devsylum.mcmmogui.menu.Clicks
import de.devsylum.mcmmogui.menu.LocaleTest
import de.devsylum.mcmmogui.menu.Overview
import de.devsylum.mcmmogui.menu.Screen
import de.devsylum.mcmmogui.menu.Screens
import de.devsylum.mcmmogui.menu.SkillEntry
import de.devsylum.mcmmogui.menu.Tab
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import de.devsylum.mcmmogui.menu.Button
import de.devsylum.mcmmogui.menu.Input
import de.devsylum.mcmmogui.menu.Nav
import net.md_5.bungee.api.dialog.ConfirmationDialog
import net.md_5.bungee.api.dialog.DialogBase
import net.md_5.bungee.api.dialog.input.TextInput
import net.md_5.bungee.api.dialog.MultiActionDialog
import net.md_5.bungee.api.dialog.NoticeDialog
import net.md_5.bungee.api.dialog.action.CustomClickAction
import net.md_5.bungee.api.dialog.body.PlainMessageBody
import net.md_5.bungee.chat.ChatVersion
import net.md_5.bungee.chat.VersionedComponentSerializer
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Object components need BungeeCord chat 1.21-R0.4 (Spigot 1.21.9+). */
class BungeeTest {

    // How Spigot writes chat for a 1.21.5+ client: click_event, hover_event
    private val SPIGOT_JSON = VersionedComponentSerializer.forVersion(ChatVersion.V1_21_5)

    private var n = 0
    private val clicks = Clicks { Key.key("mcmmo-gui", "menu.1/${n++}") }
    private val words = LocaleTest.englishWords

    private val skills = listOf("Mining", "Fishing", "Salvage").mapIndexed { i, name ->
        SkillEntry(id = "SKILL$i", name = name, icon = "iron_pickaxe", level = 100 * i, xp = 50, xpToNext = 300, rank = i + 1)
    }

    private fun adventure(c: Component) = JsonParser.parseString(GsonComponentSerializer.gson().serialize(c))

    private fun assertSame(c: Component) {
        val gson = GsonComponentSerializer.gson()
        val back = gson.deserialize(SPIGOT_JSON.toString(Bungee.component(c)))
        assertEquals(gson.serialize(c), gson.serialize(back))
        assertEquals(adventure(c), adventure(back))
    }

    private fun everyComponent(screen: Screen): List<Component> =
        listOfNotNull(screen.title, screen.exit?.label) + screen.body.map { it.text } + screen.buttons.flatMap { listOfNotNull(it.label, it.tooltip) }

    @Test
    fun `the overview - sprites, colours, tooltips and translatable words arrive as Adventure wrote them`() {
        val screen = Screens.overview(Overview(300, 4, skills), words, bedrock = false, clicks)
        everyComponent(screen).forEach(::assertSame)
    }

    @Test
    fun `the leaderboard - heads, clickable tabs and pages arrive as Adventure wrote them`() {
        val top = (1..10).map { "Player$it" to 1000 - it }
        val board = Boards.of("MINING", "mcMMO Mining Leaderboard", top, "Me", 50, 42, { UUID.nameUUIDFromBytes(it.toByteArray()) }, page = 1, hasNext = true)
        val tabs = listOf(Tab(null, "Power level", null), Tab("MINING", "Mining", "iron_pickaxe"), Tab("FISHING", "Fishing", "fishing_rod"))
        everyComponent(Screens.board(board, tabs, de.devsylum.mcmmogui.menu.Nav.Overview, bedrock = false, clicks)).forEach(::assertSame)
    }

    @Test
    fun `a treasure view - mob heads with their texture, tinted potions and hovers arrive as Adventure wrote them`() {
        val items = listOf(
            de.devsylum.mcmmogui.menu.TreasureItem("zombie_head", "item.minecraft.zombie_head", chance = 2.0),
            de.devsylum.mcmmogui.menu.TreasureItem("splash_potion", "item.minecraft.splash_potion.effect.healing", chance = 1.0, tint = 0xF82423),
            de.devsylum.mcmmogui.menu.TreasureItem("bone", "item.minecraft.bone", chance = 50.0),
        )
        val kind = de.devsylum.mcmmogui.menu.TreasureKind.SHAKE
        val page = de.devsylum.mcmmogui.menu.TreasurePage(
            kind, "Shake", 4, 8, 400, 500, 35.0, listOf(de.devsylum.mcmmogui.menu.TreasureRow(Component.translatable("entity.minecraft.zombie"), items = items)),
        )
        val screen = de.devsylum.mcmmogui.menu.Extras.treasures(page, words, bedrock = false, clicks, de.devsylum.mcmmogui.menu.Nav.Overview)
        everyComponent(screen).forEach(::assertSame)
        val json = SPIGOT_JSON.toString(Bungee.component(screen.body.last().text))
        assertEquals(true, json.contains("\"properties\""), json)
    }

    @Test
    fun `a dialog - buttons with their custom clicks, a notice without buttons`() {
        // The own overview: Done is its exit action, in the footer
        val screen = Screens.overview(Overview(300, null, skills), words, bedrock = false, clicks)
        val dialog = assertIs<MultiActionDialog>(Bungee.dialog(screen))
        assertEquals(screen.columns, dialog.columns())
        assertEquals(screen.buttons.size, dialog.actions().size)
        assertEquals(screen.buttons.map { it.key.asString() }, dialog.actions().map { (it.action() as CustomClickAction).id() })
        assertEquals(de.devsylum.mcmmogui.menu.Nav.Close, screen.exit!!.nav)
        assertEquals(screen.exit.key.asString(), (dialog.exitAction()!!.action() as CustomClickAction).id())
        assertEquals(DialogBase.AfterAction.NONE, dialog.base.afterAction())
        assertEquals(screen.body.map { it.width }, dialog.base.body().map { (it as PlainMessageBody).width() })

        // A screen with an exit gets it as the exit action, beside its buttons or alone as a notice
        val done = screen.buttons.last()
        val withExit = assertIs<MultiActionDialog>(Bungee.dialog(screen.copy(buttons = screen.buttons.dropLast(1), exit = done)))
        assertEquals(screen.buttons.size - 1, withExit.actions().size)
        assertEquals(done.key.asString(), (withExit.exitAction().action() as CustomClickAction).id())
        val notice = assertIs<NoticeDialog>(Bungee.dialog(Screen(Component.text("t"), emptyList(), emptyList(), 1, done)))
        assertEquals(done.key.asString(), (notice.action().action() as CustomClickAction).id())
    }

    @Test
    fun `« Back is the last action, no exit action - Escape closes the menu, on Bedrock a tap closes the form`() {
        val page = Screens.overview(Overview(300, null, skills), words, bedrock = false, clicks, of = de.devsylum.mcmmogui.menu.Nav.Player("Notch", de.devsylum.mcmmogui.menu.Nav.Overview))
        val dialog = assertIs<MultiActionDialog>(Bungee.dialog(page))
        assertNull(dialog.exitAction())
        assertEquals(page.buttons.last().key.asString(), (dialog.actions().last().action() as CustomClickAction).id())
        assertEquals(DialogBase.AfterAction.NONE, dialog.base.afterAction())
        assertEquals(DialogBase.AfterAction.CLOSE, Bungee.dialog(Screens.forBedrock(page)).base.afterAction())
    }

    private fun button(label: String) = Button(Component.text(label), null, 150, Nav.Close, Key.key("mcmmo-gui", "menu.1/${n++}"))

    @Test
    fun `a text field - its key, label, initial value and length limit`() {
        val screen = Screen(
            Component.text("Name the party"), emptyList(), listOf(button("Create"), button("« Back")), 2, exit = null,
            inputs = listOf(Input("text", Component.text("Party name"), "Bergwerk", 16)),
        )
        val dialog = assertIs<MultiActionDialog>(Bungee.dialog(screen))
        val input = assertIs<TextInput>(dialog.base.inputs().single())
        assertEquals("text", input.key())
        assertEquals("Bergwerk", input.initial())
        assertEquals(16, input.maxLength())
        assertEquals(Screens.INPUT_WIDTH, input.width())
        assertEquals("Party name", input.label().toPlainText())
    }

    @Test
    fun `a confirmation - yes and no, in that order`() {
        val screen = Screen(Component.text("Leave?"), emptyList(), listOf(button("Leave"), button("Cancel")), 2, exit = null, confirmation = true)
        val dialog = assertIs<ConfirmationDialog>(Bungee.dialog(screen))
        assertEquals(screen.buttons[0].key.asString(), (dialog.yes().action() as CustomClickAction).id())
        assertEquals(screen.buttons[1].key.asString(), (dialog.no().action() as CustomClickAction).id())
    }

    @Test
    fun `a text field's value is read from the click's JSON`() {
        val data = JsonObject().apply { add("text", JsonPrimitive("Lich")); add("n", JsonPrimitive(3)) }
        assertEquals("Lich", Bungee.text(data, "text"))
        assertEquals("3", Bungee.text(data, "n"))
        assertNull(Bungee.text(data, "missing"))
        assertNull(Bungee.text(null, "text"))
        assertNull(Bungee.text(JsonPrimitive("x"), "text"))
    }
}
