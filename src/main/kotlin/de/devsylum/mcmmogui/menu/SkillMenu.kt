package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.datatypes.player.McMMOPlayer
import com.gmail.nossr50.datatypes.player.PlayerProfile
import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import de.devsylum.mcmmogui.platform.Bedrock
import de.devsylum.mcmmogui.platform.Platform
import de.devsylum.mcmmogui.platform.Tasks
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

/**
 * Opens the screens and answers their clicks, each on its player's thread. Whatever comes from mcMMO's database is
 * read off the server's threads and kept for [CACHE_MILLIS], whoever looks.
 */
class SkillMenu(
    private val plugin: Plugin,
    private val source: McmmoSource,
    private val extras: McmmoExtras,
    private val platform: Platform,
    private val tasks: Tasks,
    private val icons: Boolean = true,
    /** config.yml's `party`: the party screens, and the overview's way to them. */
    partyScreens: Boolean = false,
    redirecting: Boolean = true,
    // Told before a switch (to restore first, should that still be waiting) and after it, to store what mcMMO now has
    private val switching: (Player, McMMOPlayer) -> Unit = { _, _ -> },
    private val switched: (Player, Set<Setting>) -> Unit = { _, _ -> },
) : Listener, MenuHost {

    private val lastSeen = LastSeen(tasks)

    /** Null with the party screens off. Its listener is registered with this one. */
    val party: PartyMenu? = if (partyScreens) PartyMenu(plugin, tasks, PartySource(plugin.logger, source, lastSeen::of, platform::skin), platform, this, redirecting, icons, switching, switched) else null

    private val gate = ClickGate<Nav>()
    // For Nav.Again
    private val last = ConcurrentHashMap<UUID, Nav>()
    // What a switch just changed, or that it was refused: shown once, by the next screen drawn
    private val feedback = ConcurrentHashMap<UUID, Feedback>()

    private data class Feedback(val text: String, val refused: Boolean = false)
    // The caches are keyed by lower-case name
    private val places = ConcurrentHashMap<String, Cached<Map<PrimarySkillType?, Int>>>()
    private val profiles = ConcurrentHashMap<String, Cached<PlayerProfile>>()
    // "MINING/3", "power/1"
    private val boards = ConcurrentHashMap<String, Cached<McmmoSource.BoardPage>>()

    private data class Cached<T>(val at: Long, val value: T) {
        fun fresh(now: Long) = now - at < CACHE_MILLIS
    }

    /** [player]'s thread. */
    override fun open(player: Player, nav: Nav) {
        if (nav == Nav.Close) return close(player)
        if (nav is Nav.Again && nav.reason != null) party?.again(player, nav.reason)
        val target = if (nav is Nav.Again) last[player.uniqueId] ?: Nav.Overview else nav
        val mmo = source.profile(player)
        if (mmo == null) {
            close(player)
            platform.send(player, text(source.pendingLoad()))
            return
        }
        if (target is Nav.Run) return run(player, mmo, target)
        val done = feedback.remove(player.uniqueId)
        val bedrock = isBedrock(player)
        val own = source.own(player, mmo)
        val words = source.words()
        when (target) {
            Nav.Overview -> withRanks(player) { places ->
                val link = party?.link(player)
                show(player, target) { Screens.overview(ownOverview(source.overview(own, places), player, mmo), words, bedrock, it, icons, party = link) }
            }
            is PartyNav -> party?.open(player, mmo, target, words, bedrock) ?: close(player)
            is Nav.Skill -> {
                val skill = skill(target.id) ?: return open(player, target.of ?: Nav.Overview)
                val of = target.of
                if (of == null) {
                    withRanks(player) { places ->
                        show(player, target) { Screens.skill(ownPage(source.page(own, skill, places), player, mmo, skill), words, bedrock, it, icons) }
                    }
                } else other(player, of, Nav.Skill(target.id)) { other, places, self ->
                    show(player, target) { Screens.skill(source.page(other.data, skill, places, other.name), words, bedrock, it, icons, self) }
                }
            }
            is Nav.Guide -> {
                val skill = skill(target.id) ?: return open(player, Nav.Overview)
                val guide = source.guide(skill) ?: return open(player, target.back)
                show(player, target) { Screens.guide(guide, words, bedrock, it, target.back) }
            }
            is Nav.Top -> {
                val skill = target.id?.let { skill(it) ?: return open(player, Nav.Top(null, target.back)) }
                if (skill != null && McmmoSkills.isChild(skill)) return open(player, Nav.Skill(skill.name))
                board(player, skill, target, bedrock, words)
            }
            is Nav.Ranks -> {
                // /mcrank's rules were asked when it was typed (CommandRedirect), the only way here
                val name = target.name ?: player.name
                withPlaces(player, listOf(name)) { known ->
                    val places = known[key(name)]
                    val ranks = source.ranks(target.name?.takeUnless { it.equals(player.name, ignoreCase = true) }, places ?: emptyMap())
                    show(player, target) { Screens.ranks(ranks, it, if (places == null) Screens.NOT_LOADED_RANKS else null) }
                }
            }
            is Nav.Player -> other(player, target, Nav.Overview) { other, places, self ->
                show(player, target) { Screens.overview(source.overview(other.data, places, other.name), words, bedrock, it, icons, self) }
            }
            is Nav.Treasures -> {
                val page = extras.treasures(player, mmo, target.kind) ?: return open(player, target.back)
                show(player, target) { Extras.treasures(page, words, bedrock, it, target.back, icons) }
            }
            is Nav.TreasureRow -> {
                val page = extras.treasures(player, mmo, target.of.kind) ?: return open(player, target.of.back)
                if (Extras.rows(page).none { it.index == target.row }) return open(player, target.of)
                show(player, target) { Extras.treasureRow(page, target.row, words, it, target.of)!! }
            }
            is Nav.Preferences -> {
                val switches = extras.switches(player, mmo)
                // Never an empty screen: the overview hides its link then, and /skills settings goes where it would
                if (!switches.any) return open(player, target.back)
                show(player, target) { Extras.preferences(switches, bedrock, it, target.back, done?.text, extras.blastMining(), done?.refused == true) }
            }
            Nav.Close, is Nav.Again, is Nav.Run -> close(player)
        }
    }

    /** The viewer's own overview: boosts, the settings link, and per skill its boost and whether abilities are off. */
    private fun ownOverview(overview: Overview, player: Player, mmo: McMMOPlayer): Overview {
        val boosts = extras.boosts(player, mmo)
        val switches = extras.switches(player, mmo)
        return overview.copy(skills = overview.skills.map { ownEntry(it, boosts, switches, mmo) }, boosts = boosts, settings = switches.any)
    }

    private fun ownPage(page: SkillPage, player: Player, mmo: McMMOPlayer, skill: PrimarySkillType): SkillPage {
        val boosts = extras.boosts(player, mmo)
        val switches = extras.switches(player, mmo)
        return page.copy(
            skill = ownEntry(page.skill, boosts, switches, mmo), treasures = extras.treasureLinks(player, mmo, skill), boosts = boosts,
            hardcore = extras.hardcore(skill),
        )
    }

    /** No boost line on a child skill, which gains no XP of its own, nor on one at its level cap. */
    private fun ownEntry(entry: SkillEntry, boosts: Boosts, switches: Switches, mmo: McMMOPlayer): SkillEntry {
        val skill = skill(entry.id) ?: return entry
        val boost = if (entry.child || extras.capped(mmo, skill)) null else boosts.of(entry.name)
        return entry.copy(boost = boost, abilitiesOff = extras.abilitiesOff(switches, skill))
    }

    /**
     * A switch: mcMMO's own command as the player, after the command-preprocess event other plugins listen to, then
     * [Nav.Run.then] redrawn from mcMMO's state with what changed. The event carries the line a player would type
     * (`/mcability`): command blockers often cancel any `plugin:command`. Left as it was, the command runs namespaced,
     * so that no other plugin's command of the same name answers it. Cancelled, mcMMO never ran: the screen stays and
     * says so. Where mcMMO ran and nothing changed (it refused), the menu closes, so that its chat line can be read.
     */
    private fun run(player: Player, mmo: McMMOPlayer, run: Nav.Run) {
        switching(player, mmo)
        val before = extras.switches(player, mmo)
        val event = PlayerCommandPreprocessEvent(player, typed(run.action))
        Bukkit.getPluginManager().callEvent(event)
        if (event.isCancelled) {
            feedback[player.uniqueId] = Feedback(Extras.refused(), refused = true)
            return open(player, run.then)
        }
        val line = dispatched(run.action, event.message)
        plugin.logger.info("${player.name} ran /$line from the menu")
        Bukkit.dispatchCommand(player, line)
        if (!player.isOnline) return
        val now = extras.switches(player, mmo)
        if (now == before) return close(player)
        switched(player, KeptSettings.changed(before, now))
        Extras.feedback(run.action, now)?.let { feedback[player.uniqueId] = Feedback(it) }
        open(player, run.then)
    }

    private class Other(val data: McmmoSource.Subject) {
        val name: String get() = data.name
    }

    /**
     * Whether the viewer may see the player is decided anew on every open, a click back included: distance, vanish
     * and permissions may have changed. Where /inspect would refuse, the menu closes and its refusal goes to the chat.
     */
    private fun other(player: Player, target: Nav.Player, own: Nav, then: (Other, Map<PrimarySkillType?, Int>?, Nav.Player) -> Unit) {
        val lookup = source.lookup(player, target.name)
        if (lookup.name.equals(player.name, ignoreCase = true)) return open(player, own)
        val shown = when (val decision = lookup.decision) {
            is Peek.Decision.Refused -> return refuse(player, source.refusalMessage(decision.why))
            is Peek.Decision.Shown -> decision
        }
        val self = Nav.Player(lookup.name, target.back)
        withPlaces(player, listOf(lookup.name)) { known ->
            val places = known[key(lookup.name)]
            val live = lookup.online?.takeIf { shown.live }
            if (live != null) {
                val online = live.player
                return@withPlaces then(Other(McmmoSource.Subject(online.name, live.profile, online, live)), places, self)
            }
            withProfile(player, lookup.name) { stored ->
                when {
                    stored == null -> refuse(player, text(Screens.NOT_LOADED_LEVELS, NamedTextColor.RED))
                    !stored.isLoaded -> refuse(player, source.notLoadedMessage())
                    else -> then(Other(McmmoSource.Subject(lookup.name, stored, null, null)), places, self)
                }
            }
        }
    }

    private fun refuse(player: Player, message: Component) {
        if (!player.isOnline) return
        close(player)
        platform.send(player, message)
    }

    /** Null when the database didn't answer. */
    private fun withProfile(player: Player, name: String, then: (PlayerProfile?) -> Unit) {
        val now = System.currentTimeMillis()
        if (profiles.size > PRUNE_AT) profiles.values.removeIf { !it.fresh(now) }
        profiles[key(name)]?.takeIf { it.fresh(now) }?.let { return then(it.value) }
        async(
            player,
            what = "profile of $name",
            read = { source.readProfile(name).also { profiles[key(name)] = Cached(System.currentTimeMillis(), it) } },
            then = then,
        )
    }

    private fun board(player: Player, skill: PrimarySkillType?, target: Nav.Top, bedrock: Boolean, words: Words) {
        val title = source.boardTitle(skill)
        val tabs = source.tabs()
        if (!source.mayRead(player, skill)) {
            show(player, target) {
                Screens.board(Board(skill?.name, title, emptyList(), null), tabs, target.back, bedrock, it, words.noPermission)
            }
            return
        }
        val mark = target.mark
        withPlaces(player, listOfNotNull(player.name, mark)) { known ->
            val own = known[key(player.name)]
            val marked = mark?.let { known[key(it)] }
            val markRank = marked?.get(skill)?.takeIf { it > 0 }
            val page = (target.page ?: markRank?.let(Boards::pageOf) ?: 1).coerceIn(1, Boards.MAX_PAGE)
            val markNotice = when {
                mark == null || target.page != null || markRank != null || marked == null -> null
                marked.isEmpty() -> source.doesNotExist()
                else -> Screens.noPlace(mark)
            }
            withBoard(player, skill, page) { top ->
                val board = Boards.of(
                    skill?.name, title, top?.rows ?: emptyList(), player.name, source.ownValue(player, skill), own?.get(skill),
                    platform::cachedUuid, page, top?.hasNext ?: false, mark, markNotice,
                ) { name -> Bukkit.getPlayerExact(name)?.let(platform::skin) }
                show(player, target) { Screens.board(board, tabs, target.back, bedrock, it, if (top == null) Screens.NOT_LOADED else null) }
            }
        }
    }

    /** closeDialog() alone can leave the screen the dialog came from open. */
    override fun close(player: Player) {
        platform.closeDialog(player)
        player.closeInventory()
    }

    override fun show(player: Player, nav: Nav, build: (Clicks) -> Screen) {
        if (!player.isOnline) return
        val shown = gate.show(player.uniqueId)
        try {
            val screen = styled(isBedrock(player)) { build { shown.add(it) } }
            last[player.uniqueId] = nav
            platform.show(player, screen)
        } catch (e: RuntimeException) {
            // The gate already took the old dialog's clicks: closed rather than left up, dead
            plugin.logger.warning("Could not show ${player.name} the menu ($nav): $e")
            close(player)
        }
    }

    /** Null when the database didn't answer. */
    private fun withRanks(player: Player, then: (Map<PrimarySkillType?, Int>?) -> Unit) =
        withPlaces(player, listOf(player.name)) { then(it[key(player.name)]) }

    /** Keyed by [key]; null for a name the database didn't answer for. [then] on [viewer]'s thread. */
    private fun withPlaces(viewer: Player, names: List<String>, then: (Map<String, Map<PrimarySkillType?, Int>?>) -> Unit) {
        val now = System.currentTimeMillis()
        if (places.size > PRUNE_AT) places.values.removeIf { !it.fresh(now) }
        val known = HashMap<String, Map<PrimarySkillType?, Int>?>()
        val missing = ArrayList<String>()
        for (name in names.distinctBy(::key)) {
            val hit = places[key(name)]?.takeIf { it.fresh(now) }
            if (hit != null) known[key(name)] = hit.value else missing += name
        }
        if (missing.isEmpty()) return then(known)
        async(
            viewer,
            what = "places",
            read = {
                missing.associate { name ->
                    key(name) to attempt(plugin.logger, "places of $name") {
                        source.readRanks(name).also { places[key(name)] = Cached(System.currentTimeMillis(), it) }
                    }
                }
            },
            then = { read -> then(known + (read ?: emptyMap())) },
        )
    }

    /** Null when the database didn't answer. */
    private fun withBoard(viewer: Player, skill: PrimarySkillType?, page: Int, then: (McmmoSource.BoardPage?) -> Unit) {
        val key = (skill?.name ?: POWER) + "/" + page
        val now = System.currentTimeMillis()
        if (boards.size > PRUNE_AT) boards.values.removeIf { !it.fresh(now) }
        boards[key]?.takeIf { it.fresh(now) }?.let { return then(it.value) }
        async(
            viewer,
            what = "leaderboard $key",
            read = { source.readPage(skill, page, Boards.SIZE).also { boards[key] = Cached(System.currentTimeMillis(), it) } },
            then = then,
        )
    }

    /**
     * [then] always runs while [viewer] is online, on their thread: a read that throws would leave the player on a click
     * that went nowhere.
     */
    private fun <T> async(viewer: Player, what: String, read: () -> T, then: (T?) -> Unit) {
        tasks.async {
            val value = attempt(plugin.logger, what, read)
            tasks.later(viewer) { then(value) }
        }
    }

    fun onClick(player: Player, key: Key, typed: (String) -> String? = { null }) {
        if (key.namespace() != ClickGate.NAMESPACE) return
        val clicked = gate.accept(player.uniqueId, key) ?: return
        // A text field's value comes with its button's click
        val nav = if (clicked is PartyNav.Submit) clicked.copy(typed = typed(PartyScreens.INPUT) ?: "") else clicked
        // The event may arrive off the player's thread
        tasks.now(player) { if (player.isOnline) open(player, nav) }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        val id = event.player.uniqueId
        gate.forget(id)
        last.remove(id)
        party?.forget(id)
        lastSeen.quit(id)
        feedback.remove(id)
    }

    private fun skill(id: String): PrimarySkillType? = PrimarySkillType.entries.firstOrNull { it.name == id }

    companion object {
        const val CACHE_MILLIS = 60_000L
        private const val POWER = "power"
        private const val PRUNE_AT = 500

        private fun key(name: String) = name.lowercase(Locale.ROOT)

        /** What a player would type for [action]: the line the command-preprocess event carries. */
        internal fun typed(action: Action): String = "/" + action.command

        /** The line run after the event, without its slash: mcMMO's own command where no listener changed it. */
        internal fun dispatched(action: Action, message: String): String =
            if (message == typed(action)) "mcmmo:" + action.command else message.removePrefix("/")

        fun isBedrock(player: Player): Boolean = Bedrock.isBedrock(player.uniqueId)

        /** [build] for its viewer: Java in [palette], the text colour, then the title centred ([Screens.forJava]); Bedrock in the defaults ([Palette]). */
        internal fun styled(bedrock: Boolean, palette: Palette = Palette.configured, build: () -> Screen): Screen =
            if (bedrock) Palette.using(Palette.DEFAULT) { Screens.forBedrock(build()) }
            else Screens.forJava(palette.apply(Palette.using(palette, build)))

        /** Null, and logged, when mcMMO's database didn't answer or this mcMMO's API differs from the one compiled against. */
        internal fun <T> attempt(logger: Logger, what: String, read: () -> T): T? = try {
            read()
        } catch (e: Exception) {
            logger.warning("mcMMO's database did not answer ($what): $e")
            null
        } catch (e: LinkageError) {
            logger.warning("Could not read mcMMO's database ($what), this mcMMO's API differs: $e")
            null
        }
    }
}
