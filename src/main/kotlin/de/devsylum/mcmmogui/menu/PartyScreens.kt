package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.McmmoText
import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration

/**
 * The party screens, from what PartySource read of mcMMO. Pure, like [Screens], whose frame they share: four 110 px or
 * two 150 px buttons a row, « Back as the last button, the one gold highlight per screen.
 *
 * Greyed buttons say why in the tooltip and, clicked, on top of the screen ([Nav.Again]); Bedrock, which shows neither
 * grey nor tooltips, gets the reason as the label's second line ([Screens.forBedrock]) and the explanations a Java
 * tooltip carries in the body. Invitation, offer and request screens have no exit action: Escape and Bedrock's X
 * decide nothing. Names of what mcMMO defines (skills, the party features) are mcMMO's; every sentence is ours.
 */
object PartyScreens {

    /** Buttons a list page shows: 4 × 110 px (three rows) or 2 × 150 px (four rows), « Back and Bedrock's page buttons aside. */
    const val TILE_PAGE = 12
    const val WIDE_PAGE = 8
    /** The party screen's members; with more, one fewer and "All 12 members »". */
    const val HOME_MEMBERS = 8
    const val INPUT = "text"
    const val PASSWORD_MAX = PartyRules.PASSWORD_MAX
    /** Joining takes whatever password the leader set, typed /party password included, which has no limit of its own. */
    const val JOIN_PASSWORD_MAX = 256

    // Four to a row fit every 16:9 screen at Auto GUI scale, as on the overview
    private const val GRID = Screens.OVERVIEW_BUTTON_WIDTH
    private const val WIDE = Screens.BUTTON_WIDTH
    private const val BODY = Screens.BODY_WIDTH
    private const val MORE = Screens.MORE
    private const val SEP = Screens.SEPARATOR
    // Read for each screen: the palette is the viewer's (Palette.active)
    private val TEXT: TextColor get() = Screens.TEXT
    private val SOFT: TextColor get() = Screens.SOFT
    private val FAINT: TextColor get() = Screens.FAINT
    private val HIGHLIGHT: TextColor get() = Screens.HIGHLIGHT
    private val LINK: TextColor get() = Screens.LINK
    private val RED = Screens.UNAVAILABLE_HINT
    /**
     * Red means a confirmation follows: every button that leads to one, and only those, and the confirmation's own
     * action button. Leaving, disbanding, removing, handing over the lead, ending an alliance; joining another party
     * while in one.
     */
    private val DANGER: TextColor = NamedTextColor.RED
    private val DONE: TextColor = Screens.DONE

    /** The party screen's title is the one icon: buttons carry none. */
    private const val TITLE_ICON = "bell"

    internal fun t(key: String, vararg args: Any): String = Texts.current.get("party.$key", *args)

    // ---- navigation

    /** The party screen a sub-screen belongs to, found along its « Back links. */
    fun homeOf(nav: Nav?): PartyNav.Home = when (nav) {
        is PartyNav.Home -> nav.copy(pending = false)
        is PartyNav -> homeOf(backOf(nav))
        else -> PartyNav.Home(pending = false)
    }

    private fun backOf(nav: PartyNav): Nav? = when (nav) {
        is PartyNav.Home -> nav.back
        is PartyNav.Pending -> PartyNav.Home(nav.back, pending = false)
        is PartyNav.OpenParties -> nav.back
        is PartyNav.NameParty -> nav.back
        is PartyNav.JoinPassword -> nav.back
        is PartyNav.Invite -> nav.back
        is PartyNav.FindPlayer -> nav.back
        is PartyNav.TeleportPick -> nav.back
        is PartyNav.Member -> nav.back
        is PartyNav.Members -> nav.back
        is PartyNav.LeaderPick -> nav.back
        is PartyNav.Settings -> nav.back
        is PartyNav.WhoCanJoin -> nav.back
        is PartyNav.SetPassword -> nav.back
        is PartyNav.Rename -> nav.back
        is PartyNav.Alliance -> nav.back
        is PartyNav.AllyPick -> nav.back
        is PartyNav.Confirm -> nav.back
        is PartyNav.Act -> nav.then
        is PartyNav.Submit -> nav.form
    }

    // ---- the pieces

    private fun noticeLines(notices: List<Notice>): List<Component> = notices.map { n ->
        val line = text(if (n.good) "✔ " + n.text else n.text, if (n.good) DONE else RED)
        if (n.more == null) line else Component.textOfChildren(line, text(" " + n.more, SOFT))
    }

    private fun tip(title: String, vararg lines: Component?): Component =
        Screens.lines(listOf(text(title, TEXT, TextDecoration.BOLD)) + lines.filterNotNull())

    private fun soft(s: String) = text(s, SOFT)

    private const val MARK = "\uE000"

    /** [template] with [name] in bold where [MARK] stands: the word order is the language's. */
    private fun emphasised(template: String, name: String): Component {
        val at = template.indexOf(MARK)
        if (at < 0) return text(template, TEXT)
        return Component.textOfChildren(
            text(template.substring(0, at), TEXT), text(name, TEXT, TextDecoration.BOLD), text(template.substring(at + MARK.length), TEXT),
        )
    }

    private fun body(lines: List<Component>): List<Body> = if (lines.isEmpty()) emptyList() else listOf(Body(Screens.lines(lines), BODY))

    /** A button in its state: greyed with the reason in the tooltip and as the click's red line. */
    private fun button(
        label: Component, avail: Avail, nav: Nav, width: Int, clicks: Clicks, tooltip: Component? = null, title: String? = null,
    ): Button = when (avail) {
        Avail.Ready -> Screens.button(label, tooltip, width, nav, clicks)
        is Avail.Greyed -> {
            val reason = text(avail.reason, RED)
            val tip = if (title != null) tip(title, reason) else if (tooltip != null) Screens.lines(listOf(tooltip, reason)) else reason
            Screens.button(label.color(Screens.UNAVAILABLE).let(::uncoloured), tip, width, Nav.Again(avail.reason), clicks, reason)
        }
    }

    /** A greyed label is grey throughout, whatever colour its parts had. */
    private fun uncoloured(c: Component): Component = c.children(c.children().map { uncoloured(it.color(null)) })

    /** A player's tile: the head before the name where both fit; Bedrock writes what Java shows by colour. */
    private fun playerLabel(
        name: String, uuid: java.util.UUID?, skin: Skin?, bedrock: Boolean, color: TextColor? = null, tags: List<String> = emptyList(),
    ): Component {
        if (bedrock) return text(name + tags.joinToString("") { " ($it)" }, color)
        val withHead = Screens.features.objects && LabelWidth.fits(LabelWidth.ICON + LabelWidth.of(name), GRID)
        return if (withHead) Component.textOfChildren(Screens.head(name, uuid, skin), text(" "), text(name, color)) else text(name, color)
    }

    /** [icons]: config.yml's `icons`. */
    private fun icon(label: String, item: String, width: Int, bedrock: Boolean, icons: Boolean): Component =
        Screens.iconLabel(label, item, width, !Screens.sprites(icons, bedrock))

    /** "Join Bergwerk", or "Join" where the name makes it too long. */
    private fun fitted(full: String, short: String, width: Int): String = if (LabelWidth.fits(LabelWidth.of(full), width)) full else short

    /** The body's page links on Java, page buttons on Bedrock (before « Back). */
    private fun paging(page: Int, pages: Int, bedrock: Boolean, clicks: Clicks, width: Int, nav: (Int) -> Nav): Pair<Component?, List<Button>> {
        if (pages <= 1) return null to emptyList()
        val targets = buildList {
            if (page > 1) add(Screens.PREVIOUS_PAGE to page - 1)
            if (page < pages) add(Screens.NEXT_PAGE to page + 1)
        }
        val here = soft(Screens.page(page))
        if (bedrock) return here to targets.map { (label, n) -> Screens.button(label, null, width, nav(n), clicks) }
        val links = targets.map { (label, n) -> Screens.link(label.color(LINK), nav(n), clicks) }
        return Component.join(JoinConfiguration.separator(text(SEP, FAINT)), listOf(here) + links) to emptyList()
    }

    private fun pages(count: Int, size: Int) = maxOf(1, (count + size - 1) / size)

    private fun <T> slice(items: List<T>, page: Int, size: Int): List<T> = items.drop((page - 1) * size).take(size)

    private fun screen(title: Component, body: List<Body>, buttons: List<Button>, columns: Int, back: Nav?, clicks: Clicks, exit: Boolean = false): Screen {
        if (back != null) return Screens.withBack(title, body, buttons, columns, back, clicks)
        val done = if (exit) Screens.button(Screens.CLOSE, null, WIDE, Nav.Close, clicks) else null
        return Screen(title, body, buttons, columns, done)
    }

    /**
     * One text field, one action and « Back: Geyser's custom form puts both into its dropdown, the action first.
     * [initial] is cut to [max]: Paper and the client refuse a longer one, and it comes from places that don't keep to
     * the field's limit (a party named by typed /party create, what a Bedrock form sent back).
     */
    private fun form(
        title: String, lines: List<Component>, label: String, initial: String, max: Int, action: String, submit: PartyNav, back: Nav, clicks: Clicks,
    ): Screen = Screen(
        text(title), body(lines),
        listOf(Screens.button(text(action), null, WIDE, PartyNav.Submit(submit), clicks), Screens.button(Screens.BACK, null, WIDE, back, clicks)),
        2, exit = null, inputs = listOf(Input(INPUT, text(label), initial.take(max), max)),
    )

    private fun pendingLabel(kind: PendingKind, party: String) =
        t(if (kind == PendingKind.ALLIANCE) "pending.alliance" else "pending.invitation", party) + MORE

    /** Java: links in the body, in spotlight: it waits on the viewer. Bedrock: the first buttons. */
    private fun pendingLinks(pending: List<Pair<PendingKind, String>>, here: Nav?, bedrock: Boolean, clicks: Clicks, width: Int): Pair<List<Component>, List<Button>> {
        val back = (here as? PartyNav.Home)?.back
        val navs = pending.map { (kind, party) -> pendingLabel(kind, party) to PartyNav.Pending(kind, back) }
        val color = Screens.SPOTLIGHT
        if (bedrock) return emptyList<Component>() to navs.map { (label, nav) -> Screens.button(text(label, color), null, width, nav, clicks) }
        return navs.map { (label, nav) -> Screens.link(text(label, color, TextDecoration.UNDERLINED), nav, clicks) } to emptyList()
    }

    private fun accessName(access: Access) = t(
        when (access) {
            Access.INVITE_ONLY -> "access.invite-only"
            Access.ANYONE -> "access.anyone"
            Access.PASSWORD -> "access.password"
        },
    )

    /** The access on its own, where no "Who can join" names what it is: "Anyone can join", "Password required". */
    private fun accessStatus(access: Access) = t(
        when (access) {
            Access.INVITE_ONLY -> "status.invite-only"
            Access.ANYONE -> "status.anyone"
            Access.PASSWORD -> "status.password"
        },
    )

    private fun count(members: Int, online: Int, maxSize: Int): String =
        if (maxSize >= 1) "${Format.number(members)}/${Format.number(maxSize)}" else t("open.online", Format.number(online))

    /** "A, B and C" with the locale's separators: "A、B和C" in Chinese, "A、B、C" in Japanese. */
    internal fun joinAnd(items: List<String>): String =
        if (items.size <= 1) items.joinToString("") else items.dropLast(1).joinToString(t("list.separator")) + t("list.and") + items.last()

    /** "Anyone: " before what it means, "誰でも：" in Japanese. */
    private fun labelled(label: String): String = label + t("label.separator")

    /** Two sentences as one line: a space between them, none in Chinese or Japanese. */
    private fun sentences(first: String, second: String): String = first + t("sentence.separator") + second

    // ---- the overview's link

    /** The overview's link: "Party", without the party's name. */
    fun link(): String = t("link.none")

    // ---- no party

    fun noParty(view: NoParty, self: PartyNav.Home, words: Words, bedrock: Boolean, clicks: Clicks): Screen {
        val here = self.copy(pending = false)
        val lines = noticeLines(view.notices).toMutableList()
        // Without a party, an unlock list with ✔ and levels would read as the player's own: just what parties have
        if (view.features.isNotEmpty()) lines += text(t("pitch", joinAnd(view.features.map { McmmoText.inSentence(it.name) })))
        val (links, pendingButtons) = pendingLinks(view.pending, here, bedrock, clicks, WIDE)
        lines += links
        val buttons = pendingButtons.toMutableList()
        if (view.create) {
            // As mcMMO's /party create: the player names the party first, on a screen of its own
            buttons += Screens.button(text(t("create") + MORE), null, WIDE, PartyNav.NameParty(null, "", here), clicks)
        }
        if (view.open != null) {
            val avail = if (view.open == 0) Avail.Greyed(t("open.none")) else Avail.Ready
            val label = if (view.open == 0) t("title.open") else openLabel(view.open)
            buttons += button(text(label), avail, PartyNav.OpenParties(1, here), WIDE, clicks)
        }
        return screen(text(t("link.none")), body(lines), buttons, 2, self.back, clicks, exit = true)
    }

    /** "Open parties (12) »" */
    internal fun openLabel(count: Int) = t("title.open") + " (" + Format.number(count) + ")" + MORE

    // ---- the party screen

    fun home(view: PartyHome, self: PartyNav.Home, words: Words, bedrock: Boolean, clicks: Clicks, icons: Boolean = true): Screen {
        val here = self.copy(pending = false)
        val party = view.party
        val lines = noticeLines(view.notices).toMutableList()
        val levelLine = text(Screens.levelXp(party.level, party.xp, party.xpToNext))
        lines += if (party.xpToNext > 0) {
            val fraction = Format.fraction(party.xp, party.xpToNext)
            Screens.lines(listOf(levelLine, Component.textOfChildren(Format.bar(fraction, 30), text(" " + Format.percent(fraction), SOFT))))
        } else levelLine
        lines += Screens.abilityLines(view.features, words, bedrock, named = true)
        val status = listOfNotNull(accessStatus(party.access), party.leader?.let { t("leader", it.name) }, t("online", Format.number(party.online), Format.number(party.members.size)))
        lines += soft(status.joinToString(SEP))
        // Bedrock has no tooltips: the body names whom the direct teleport goes to
        val direct = view.teleportTo
        if (bedrock && direct != null && view.teleport == Avail.Ready) lines += soft(t("teleport.to", direct))
        val (links, pendingButtons) = pendingLinks(view.pending, here, bedrock, clicks, GRID)
        lines += links

        val buttons = pendingButtons.toMutableList()
        view.invite?.let { avail ->
            val color = if (view.inviteHighlight) HIGHLIGHT else LINK
            buttons += button(text(t("invite") + MORE, color), avail, PartyNav.Invite(1, null, here), GRID, clicks)
        }
        view.chat?.let { on ->
            buttons += Screens.button(text(t(if (on) "chat.on" else "chat.off"), LINK), null, GRID, PartyNav.Act(PartyAction.ToggleChat, here), clicks)
        }
        view.teleport?.let { avail ->
            val nav = if (direct != null) PartyNav.Act(PartyAction.Teleport(direct), here) else PartyNav.TeleportPick(here)
            val label = if (direct != null) t("teleport") else t("teleport") + MORE
            // The label names nobody: the tooltip says whom a direct teleport goes to
            val tooltip = direct?.let { tip(t("teleport.to", it)) }
            buttons += button(text(label, LINK), avail, nav, GRID, clicks, tooltip)
        }
        buttons += Screens.button(text(t("settings") + MORE, LINK), null, GRID, PartyNav.Settings(here), clicks)

        val members = sorted(party.members)
        val shown = if (members.size > HOME_MEMBERS) members.take(HOME_MEMBERS - 1) else members
        buttons += shown.map { memberButton(it, view.autoKickDays, bedrock, here, clicks) }
        if (members.size > HOME_MEMBERS) {
            buttons += Screens.button(text(t("members.all", Format.number(members.size)) + MORE), null, GRID, PartyNav.Members(1, here), clicks)
        }
        val title = icon(party.name, TITLE_ICON, BODY, bedrock, icons)
        return screen(title, body(lines), buttons, Screens.COLUMNS, self.back, clicks, exit = true)
    }

    /** The leader first, then the members online, then those offline; by name within. */
    internal fun sorted(members: List<PartyMember>): List<PartyMember> = members.sortedWith(
        compareBy<PartyMember>({ !it.leader }, { !it.online }, { it.name.lowercase(Texts.current.locale) }),
    )

    private fun whereLine(m: PartyMember): String = when {
        m.self -> t("member.you")
        !m.online -> m.offlineMillis?.let { t("member.offline-for", PartyRules.duration(it)) } ?: t("member.offline")
        m.distance != null -> t("member.online") + SEP + t("member.distance", Format.number(m.distance))
        m.otherWorld -> t("member.online") + SEP + t("member.dimension.other")
        else -> t("member.online")
    }

    private fun memberLines(m: PartyMember, autoKickDays: Int?): List<Component> = listOfNotNull(
        if (m.leader) text(t("member.leader") + (if (m.self) SEP + t("member.you") else "")) else null,
        if (m.leader && m.self) null else text(whereLine(m), if (m.online || m.self) null else SOFT),
        if (!m.online && !m.self && autoKickDays != null) soft(t("member.autokick", PartyRules.duration(autoKickDays * 86_400_000L))) else null,
        m.shares?.let { soft(t(if (it) "member.shares" else "member.too-far")) },
    )

    private fun memberButton(m: PartyMember, autoKickDays: Int?, bedrock: Boolean, back: Nav, clicks: Clicks): Button {
        val color = if (m.online || m.self) null else SOFT
        val tags = listOfNotNull(if (m.leader) t("member.leader") else null, if (!m.online && !m.self) t("member.offline") else null)
        val label = playerLabel(m.name, m.uuid, m.skin, bedrock, color, tags)
        return Screens.button(label, tip(m.name, *memberLines(m, autoKickDays).toTypedArray()), GRID, PartyNav.Member(m.uuid, back), clicks)
    }

    fun members(party: PartyInfo, self: PartyNav.Members, autoKickDays: Int?, bedrock: Boolean, clicks: Clicks): Screen {
        val all = party.members.sortedWith(compareBy<PartyMember>({ !it.online && !it.self }, { it.name.lowercase(Texts.current.locale) }))
        val pages = pages(all.size, TILE_PAGE)
        val page = self.page.coerceIn(1, pages)
        val (pageLine, pageButtons) = paging(page, pages, bedrock, clicks, GRID) { self.copy(page = it) }
        val here = self.copy(page = page)
        val buttons = slice(all, page, TILE_PAGE).map { memberButton(it, autoKickDays, bedrock, here, clicks) } + pageButtons
        return Screens.withBack(text(t("title.members", party.name)), body(listOfNotNull(pageLine)), buttons, Screens.COLUMNS, self.back, clicks)
    }

    // ---- pending

    private fun later(back: Nav?, inParty: Boolean, clicks: Clicks, width: Int): Button {
        val label = if (inParty) t("your-party") + MORE else t("later")
        return Screens.button(text(label), null, width, PartyNav.Act(PartyAction.Later, PartyNav.Home(back, pending = false)), clicks)
    }

    /** "Leader: Funkenflug · Level 4", and how many are online where given. */
    private fun about(e: PartyEntry, level: Boolean = true, online: Boolean = false) = listOfNotNull(
        t("leader", e.leader),
        if (level) Screens.level(e.level) else null,
        if (online) t("online", Format.number(e.online), Format.number(e.members)) else null,
    ).joinToString(SEP)

    fun invitation(view: InvitationView, self: PartyNav.Pending, bedrock: Boolean, clicks: Clicks): Screen {
        val p = view.party
        val lines = noticeLines(view.notices).toMutableList()
        lines += Screens.lines(
            listOf(
                emphasised(t("pending.invitation", MARK), p.name),
                soft(about(p, online = true)),
            ),
        )
        view.invitedBy?.let { lines += soft(t("invitation.by", it)) }
        if (view.current != null) leavingLine(view.current, view.leaving)?.let { lines += text(it, TEXT) }

        val buttons = mutableListOf<Button>()
        val home = PartyNav.Home(self.back, pending = false)
        view.join?.let { avail ->
            val label = fitted(t("join", p.name), t("join.short"), WIDE)
            // In a party, accepting leaves it: red, and asked first with what it costs
            val (color, nav) = if (view.current != null) DANGER to PartyNav.Confirm(PartyAction.Accept(confirmed = true), self)
            else HIGHLIGHT to PartyNav.Act(PartyAction.Accept(), home)
            buttons += button(text(label, color), avail, nav, WIDE, clicks)
        }
        buttons += Screens.button(text(t("decline")), null, WIDE, PartyNav.Act(PartyAction.Decline, self), clicks)
        if (view.chooseLeader && view.current != null) {
            buttons += Screens.button(text(t("choose-leader") + MORE), null, WIDE, PartyNav.LeaderPick(self, self), clicks)
        }
        buttons += later(self.back, view.current != null, clicks, WIDE)
        return Screen(text(t("title.invitation")), body(lines), buttons, 2, exit = null)
    }

    /** What leaving [party] does; null when nothing worth saying. */
    private fun leavingLine(party: String, leaving: Leaving?): String? = when (leaving) {
        is Leaving.Successor -> sentences(t("consequence.leave", party), successor(leaving))
        is Leaving.Deleted -> deleted(leaving)
        Leaving.Nothing -> t("consequence.leave", party)
        null -> null
    }

    /** "Lichtung becomes the leader.", "Lichtung (Offline) becomes the leader." */
    private fun successor(s: Leaving.Successor) = t("leave.successor", if (s.online) s.name else s.name + " (" + t("member.offline") + ")")

    private fun deleted(d: Leaving.Deleted) = t("leave.deleted", d.party, Format.number(d.level))

    fun offer(view: OfferView, self: PartyNav.Pending, bedrock: Boolean, clicks: Clicks): Screen {
        val p = view.from
        val lines = noticeLines(view.notices).toMutableList()
        lines += Screens.lines(listOf(text(t("pending.alliance", p.name), TEXT), soft(about(p))))
        lines += soft(t("alliance.text"))
        val home = PartyNav.Home(self.back, pending = false)
        val buttons = listOfNotNull(
            view.accept?.let { button(text(t("accept"), HIGHLIGHT), it, PartyNav.Act(PartyAction.AcceptAlliance, home), GRID, clicks) },
            Screens.button(text(t("decline")), null, GRID, PartyNav.Act(PartyAction.DeclineAlliance, self), clicks),
            later(self.back, true, clicks, GRID),
        )
        return Screen(text(t("title.alliance-offer")), body(lines), buttons, 3, exit = null)
    }

    fun request(view: RequestView, self: PartyNav.Pending, bedrock: Boolean, clicks: Clicks): Screen {
        val lines = noticeLines(view.notices).toMutableList()
        lines += text(t("request", view.from), TEXT)
        lines += soft(t("request.expires", PartyRules.clock(view.expiresIn)))
        val home = PartyNav.Home(self.back, pending = false)
        val buttons = listOfNotNull(
            view.accept?.let { button(text(t("accept"), HIGHLIGHT), it, PartyNav.Act(PartyAction.AcceptTeleport, home), GRID, clicks) },
            Screens.button(text(t("decline")), null, GRID, PartyNav.Act(PartyAction.DeclineTeleport, home), clicks),
            later(self.back, true, clicks, GRID),
        )
        return Screen(text(t("title.teleport-request")), body(lines), buttons, 3, exit = null)
    }

    // ---- joining

    fun nameParty(nav: PartyNav.NameParty, clicks: Clicks): Screen = form(
        t("title.name"), listOfNotNull(nav.error?.let { text(it, RED) }, soft(t("name.rule", PartyRules.NAME_MAX))),
        t("name.label"), nav.typed, PartyRules.NAME_MAX, t("create"), nav, nav.back, clicks,
    )

    fun joinPassword(nav: PartyNav.JoinPassword, clicks: Clicks): Screen = form(
        t("join", nav.party), listOfNotNull(nav.error?.let { text(it, RED) }, soft(t("join-password.about"))),
        t("access.password"), nav.typed, JOIN_PASSWORD_MAX, t("join.short"), nav, nav.back, clicks,
    )

    /**
     * "Steinbruch · 4/8", "Nordwacht · password": what decides the click is in the label. Where it doesn't fit, the
     * count goes first, then the name is shortened; the state word stays.
     */
    internal fun entryLabel(name: String, state: String?, count: String?, width: Int = WIDE): String {
        fun join(n: String, c: String?) = listOfNotNull(n, state, c).joinToString(SEP)
        val fits = { s: String -> LabelWidth.fits(LabelWidth.of(s), width) }
        if (fits(join(name, count))) return join(name, count)
        if (fits(join(name, null))) return join(name, null)
        var cut = name
        while (cut.length > 1 && !fits(join("$cut…", null))) cut = cut.dropLast(1)
        return join("$cut…", null)
    }

    private fun entryButton(e: PartyEntry, nav: Nav, bedrock: Boolean, clicks: Clicks, open: Boolean, color: TextColor? = null): Button {
        val state = when {
            open && e.full() -> t("open.full")
            open && e.password -> t("open.password")
            else -> null
        }
        val count = count(e.members, e.online, e.maxSize)
        val label = entryLabel(e.name, state, count)
        val info = t("online", Format.number(e.online), Format.number(e.members)) + SEP + Screens.level(e.level)
        val shown = if (bedrock && e.avail == Avail.Ready) Component.textOfChildren(text(label, color), Component.newline(), soft(info)) else text(label, color)
        val tooltip = tip(e.name, text(about(e)), text(t("online", Format.number(e.online), Format.number(e.members))))
        return button(shown, e.avail, nav, WIDE, clicks, if (e.avail == Avail.Ready) tooltip else null, title = if (e.avail == Avail.Ready) null else e.name)
    }

    private fun PartyEntry.full() = maxSize >= 1 && members >= maxSize

    /**
     * [current]: the viewer's own party, which joining another leaves. Then each entry is red and asks first; one with a
     * password asks once it has the password.
     */
    fun openParties(entries: List<PartyEntry>, self: PartyNav.OpenParties, bedrock: Boolean, clicks: Clicks, current: String? = null): Screen {
        val pages = pages(entries.size, WIDE_PAGE)
        val page = self.page.coerceIn(1, pages)
        val here = self.copy(page = page)
        val (pageLine, pageButtons) = paging(page, pages, bedrock, clicks, WIDE) { self.copy(page = it) }
        val joined = homeOf(self)
        val buttons = slice(entries, page, WIDE_PAGE).map { e ->
            val nav = when {
                e.password -> PartyNav.JoinPassword(e.name, null, "", here)
                current != null -> PartyNav.Confirm(PartyAction.Join(e.name, confirmed = true), here)
                else -> PartyNav.Act(PartyAction.Join(e.name), joined)
            }
            entryButton(e, nav, bedrock, clicks, open = true, color = if (current != null) DANGER else null)
        } + pageButtons
        val lines = listOfNotNull(if (entries.isEmpty()) text(t("open.none"), TEXT) else null, pageLine)
        return Screens.withBack(text(t("title.open")), body(lines), buttons, 2, self.back, clicks)
    }

    // ---- inviting

    fun invite(view: InviteView, self: PartyNav.Invite, bedrock: Boolean, clicks: Clicks): Screen {
        val pages = pages(view.candidates.size, TILE_PAGE)
        val page = self.page.coerceIn(1, pages)
        val here = self.copy(page = page)
        val lines = noticeLines(view.notices).toMutableList()
        // What the screen has to say, so white: grey is for what is said beside something else
        if (view.candidates.isEmpty()) lines += text(if (view.filter != null) t("find.none", view.filter) else t("invite.nobody"), TEXT)
        val (pageLine, pageButtons) = paging(page, pages, bedrock, clicks, GRID) { self.copy(page = it) }
        pageLine?.let { lines += it }
        val find = Screens.button(text(t("title.find") + MORE, LINK), null, GRID, PartyNav.FindPlayer(null, view.filter ?: "", here), clicks)
        val players = slice(view.candidates, page, TILE_PAGE).map { c ->
            val where = if (c.distance != null) t("member.distance", Format.number(c.distance)) else t("member.online")
            val tooltip = if (c.invited) tip(c.name, soft(t("tag.invited"))) else tip(c.name, text(where))
            val tags = if (c.invited) listOf(t("tag.invited")) else emptyList()
            Screens.button(playerLabel(c.name, c.uuid, c.skin, bedrock, if (c.invited) SOFT else null, tags), tooltip, GRID, PartyNav.Act(PartyAction.Invite(c.name), here), clicks)
        }
        val title = if (view.filter != null) t("title.invite") + SEP + view.filter else t("title.invite")
        return Screens.withBack(text(title), body(lines), listOf(find) + players + pageButtons, Screens.COLUMNS, self.back, clicks)
    }

    fun findPlayer(nav: PartyNav.FindPlayer, clicks: Clicks): Screen = form(
        t("title.find"), listOfNotNull(nav.error?.let { text(it, RED) }),
        t("find.label"), nav.typed, PartyRules.NAME_MAX, t("find.search"), nav, nav.back, clicks,
    )

    // ---- teleporting

    fun teleportPick(targets: List<TeleportTarget>, notices: List<Notice>, self: PartyNav.TeleportPick, bedrock: Boolean, clicks: Clicks): Screen {
        val pages = pages(targets.size, TILE_PAGE)
        val page = self.page.coerceIn(1, pages)
        val here = self.copy(page = page)
        val (pageLine, pageButtons) = paging(page, pages, bedrock, clicks, GRID) { self.copy(page = it) }
        val lines = noticeLines(notices) + listOfNotNull(pageLine)
        val buttons = slice(targets, page, TILE_PAGE).map { target ->
            button(playerLabel(target.name, target.uuid, target.skin, bedrock), target.avail, PartyNav.Act(PartyAction.Teleport(target.name), here), GRID, clicks, title = target.name)
        } + pageButtons
        return Screens.withBack(text(t("teleport")), body(lines), buttons, Screens.COLUMNS, self.back, clicks)
    }

    fun memberCard(card: MemberCard, self: PartyNav.Member, bedrock: Boolean, clicks: Clicks): Screen {
        val m = card.member
        val lines = noticeLines(card.notices).toMutableList()
        val status = memberLines(m, card.autoKickDays).toMutableList()
        card.power?.let { status += soft(Screens.powerLevel(it)) }
        lines += Screens.lines(status)
        val buttons = mutableListOf<Button>()
        card.teleport?.let { buttons += button(text(t("teleport"), TEXT), it, PartyNav.Act(PartyAction.Teleport(m.name), self), WIDE, clicks) }
        card.skills?.let { buttons += button(text(Screens.overviewTitle(null) + MORE), it, Nav.Player(m.name, self), WIDE, clicks) }
        card.makeLeader?.let { buttons += button(text(t("make-leader"), DANGER), it, PartyNav.Confirm(PartyAction.MakeLeader(m.uuid, m.name), self), WIDE, clicks) }
        card.remove?.let { buttons += button(text(t("remove"), DANGER), it, PartyNav.Confirm(PartyAction.Remove(m.uuid, m.name), self), WIDE, clicks) }
        val title = if (bedrock || !Screens.features.objects) text(m.name) else Component.textOfChildren(Screens.head(m.name, m.uuid, m.skin), text(" "), text(m.name))
        return Screens.withBack(title, body(lines), buttons, 2, self.back, clicks)
    }

    fun leaderPick(party: PartyInfo, self: PartyNav.LeaderPick, bedrock: Boolean, clicks: Clicks): Screen {
        val online = party.members.filter { it.online && !it.self }.sortedBy { it.name.lowercase(Texts.current.locale) }
        val pages = pages(online.size, TILE_PAGE)
        val page = self.page.coerceIn(1, pages)
        val (pageLine, pageButtons) = paging(page, pages, bedrock, clicks, GRID) { self.copy(page = it) }
        val lines = listOfNotNull(if (online.isEmpty()) text(t("leader-pick.nobody"), TEXT) else null, pageLine)
        val buttons = slice(online, page, TILE_PAGE).map { m ->
            Screens.button(playerLabel(m.name, m.uuid, m.skin, bedrock), null, GRID, PartyNav.Act(PartyAction.MakeLeader(m.uuid, m.name), self.then), clicks)
        } + pageButtons
        return Screens.withBack(text(t("choose-leader")), body(lines), buttons, Screens.COLUMNS, self.back, clicks)
    }

    // ---- settings

    fun settings(view: SettingsView, self: PartyNav.Settings, bedrock: Boolean, clicks: Clicks): Screen {
        val party = view.party
        val lines = noticeLines(view.notices).toMutableList()
        val about = listOfNotNull(party.name, Screens.level(party.level), if (view.viewerLeads) null else party.leader?.let { t("leader", it.name) })
        lines += soft(about.joinToString(SEP))
        val share = t(if (view.xpShareUpTo) "xp-share.text.up-to" else "xp-share.text", "${view.xpShareBonus} %", Format.number(view.xpShareRange))
        if (bedrock && view.xpShare != null) lines += soft(share)
        // Greyed (not here, below its level), a click changes nothing: what it is now, without "Next"
        val teleportsReady = view.teleportsAvail == Avail.Ready
        val teleports = view.teleports?.let { mode -> teleportsHelp(mode, view.teleportsNext.takeIf { teleportsReady }) }
        // Bedrock has no tooltips: what the teleport setting does, now and after a tap, in the body
        if (bedrock && teleports != null) lines += Screens.lines(listOf(Screens.header(t("ptp.name"))) + teleports)
        val buttons = mutableListOf<Button>()
        view.whoCanJoin?.let { buttons += button(text(t("who-can-join", accessName(party.access)) + MORE), it, PartyNav.WhoCanJoin(self), WIDE, clicks, title = t("title.who-can-join")) }
        view.rename?.let { buttons += button(text(t("rename") + MORE), it, PartyNav.Rename(null, null, self), WIDE, clicks) }
        view.xpShare?.let {
            val label = t(if (party.xpShare) "xp-share.on" else "xp-share.off")
            buttons += button(text(label), it, PartyNav.Act(PartyAction.XpShare(!party.xpShare), self), WIDE, clicks, tip(McmmoText.XP_SHARING.get(), text(share)))
        }
        view.alliance?.let { buttons += button(text(t("alliance") + MORE), it, PartyNav.Alliance(self), WIDE, clicks, title = t("alliance")) }
        val mode = view.teleports
        if (mode != null && view.teleportsAvail != null && teleports != null) {
            val nav = PartyNav.Act(PartyAction.TeleportsToMe(view.teleportsNext ?: mode), self)
            // Greyed, the tooltip keeps what the setting does now above the reason
            val tooltip = tip(t("ptp.name"), *teleports.toTypedArray())
            buttons += button(text(teleportsLabel(mode)), view.teleportsAvail, nav, WIDE, clicks, tooltip, title = if (teleportsReady) t("ptp.name") else null)
        }
        if (view.leave) buttons += Screens.button(text(t("leave"), DANGER), null, WIDE, PartyNav.Confirm(PartyAction.Leave, self), clicks)
        view.disband?.let { buttons += button(text(t("disband"), DANGER), it, PartyNav.Confirm(PartyAction.Disband, self), WIDE, clicks) }
        return Screens.withBack(text(t("settings")), body(lines), buttons, 2, self.back, clicks)
    }

    private fun modeKey(mode: TeleportMode) = mode.name.lowercase(java.util.Locale.ROOT)

    /** "Teleports to me: Ask me", the button's label and the line after a click. */
    fun teleportsLabel(mode: TeleportMode): String = t("ptp.label", t("ptp." + modeKey(mode)))

    /** What the setting does as it stands, and where a click takes it: the tooltip on Java, the body on Bedrock. */
    private fun teleportsHelp(mode: TeleportMode, next: TeleportMode?): List<Component> = listOfNotNull(
        text(t("ptp.about." + modeKey(mode)), TEXT),
        next?.let { soft(t("ptp.next", t("ptp.about." + modeKey(it)))) },
    )

    fun whoCanJoin(view: AccessView, self: PartyNav.WhoCanJoin, bedrock: Boolean, clicks: Clicks): Screen {
        val current = view.party.access
        val lines = noticeLines(view.notices).toMutableList()
        // The one consequence a name doesn't say: the party is listed, and every member may invite
        if (view.anyone != null || current == Access.ANYONE) {
            lines += Component.textOfChildren(text(labelled(accessName(Access.ANYONE)), TEXT), soft(t("access.anyone.about")))
        }
        val buttons = mutableListOf<Button>()
        fun option(access: Access, avail: Avail?, nav: Nav) {
            if (avail == null && access != current) return
            val chosen = access == current
            // The chosen option shows the state; only the password one leads on, to a new password, with the permission
            val leadsOn = access == Access.PASSWORD && (!chosen || avail != null)
            val name = accessName(access) + if (leadsOn) MORE else ""
            val shown = if (chosen) Component.textOfChildren(text("✔ ", DONE), text(name)) else text(name)
            buttons += if (!leadsOn && chosen) Screens.button(shown, null, WIDE, self, clicks)
            else button(shown, avail ?: Avail.Ready, nav, WIDE, clicks)
        }
        option(Access.INVITE_ONLY, view.inviteOnly, PartyNav.Act(PartyAction.InviteOnly, self))
        option(Access.ANYONE, view.anyone, PartyNav.Act(PartyAction.Anyone, self))
        option(Access.PASSWORD, view.password, PartyNav.SetPassword(null, "", self))
        return Screens.withBack(text(t("title.who-can-join")), body(lines), buttons, 2, self.back, clicks)
    }

    fun setPassword(nav: PartyNav.SetPassword, clicks: Clicks): Screen = form(
        t("title.password"), listOfNotNull(nav.error?.let { text(it, RED) }),
        t("access.password"), nav.typed, PASSWORD_MAX, t("title.password"), nav, nav.back, clicks,
    )

    fun rename(nav: PartyNav.Rename, current: String, clicks: Clicks): Screen = form(
        t("rename"), listOfNotNull(nav.error?.let { text(it, RED) }, soft(t("name.rule", PartyRules.NAME_MAX))),
        t("name.label"), nav.typed ?: current, PartyRules.NAME_MAX, t("rename"), nav, nav.back, clicks,
    )

    fun alliance(view: AllianceView, self: PartyNav.Alliance, clicks: Clicks): Screen {
        val lines = noticeLines(view.notices).toMutableList()
        lines += soft(t("alliance.text"))
        val ally = view.ally
        lines += if (ally == null) text(t("alliance.none", view.party.name), TEXT)
        else Screens.lines(listOf(text(t("alliance.with", view.party.name, ally.name), TEXT), soft(about(ally, level = false, online = true))))
        val buttons = mutableListOf<Button>()
        if (ally == null) view.offer?.let { buttons += button(text(t("alliance.offer") + MORE), it, PartyNav.AllyPick(1, self), WIDE, clicks) }
        else view.end?.let { buttons += button(text(t("end-alliance"), DANGER), it, PartyNav.Confirm(PartyAction.EndAlliance, self), WIDE, clicks) }
        return Screens.withBack(text(t("alliance")), body(lines), buttons, 2, self.back, clicks)
    }

    fun allyPick(entries: List<PartyEntry>, self: PartyNav.AllyPick, bedrock: Boolean, clicks: Clicks): Screen {
        val pages = pages(entries.size, WIDE_PAGE)
        val page = self.page.coerceIn(1, pages)
        val (pageLine, pageButtons) = paging(page, pages, bedrock, clicks, WIDE) { self.copy(page = it) }
        val buttons = slice(entries, page, WIDE_PAGE).map { e ->
            entryButton(e, PartyNav.Act(PartyAction.OfferAlliance(e.name), self.back), bedrock, clicks, open = false)
        } + pageButtons
        val lines = listOfNotNull(if (entries.isEmpty()) text(t("alliance.offer.none"), TEXT) else null, pageLine)
        return Screens.withBack(text(t("alliance.offer")), body(lines), buttons, 2, self.back, clicks)
    }

    // ---- confirmations

    /**
     * A confirmation where the second button is a harmless Cancel, which Escape runs too. Leaving as the leader while
     * the successor is offline has a third choice, so it is a multi-action screen without exit action. The body says
     * what the click does, as its first line, then what follows from it: the title sits at the top of the screen,
     * away from the buttons, and is only extra. The action button is red, as is every button that leads here.
     *
     * [chooseLeader]: as on the invitation, the viewer leads, has the owner permission and someone else is online.
     * [joining]: for joining another party or accepting its invitation, that party's name; joining leaves [party] as
     * leaving does, so it says the same.
     */
    fun confirm(nav: PartyNav.Confirm, party: PartyInfo, leaving: Leaving?, chooseLeader: Boolean, clicks: Clicks, joining: String? = null): Screen {
        val home = homeOf(nav)
        val cancel = Screens.button(Screens.CANCEL, null, WIDE, nav.back, clicks)
        fun confirmation(title: String, lines: List<Component>, label: String, then: Nav): Screen = Screen(
            text(title), body(lines), listOf(Screens.button(text(label, DANGER), null, WIDE, PartyNav.Act(nav.action, then), clicks), cancel), 2,
            exit = null, confirmation = true,
        )
        /** Leaving [party], by itself or for [joining]: what becomes of it, and the way to hand the lead on first. */
        fun leaves(title: String, label: String, lines: List<Component>): Screen {
            if (chooseLeader && leaving is Leaving.Successor && !leaving.online) {
                val buttons = listOf(
                    Screens.button(text(label, DANGER), null, WIDE, PartyNav.Act(nav.action, home), clicks),
                    Screens.button(text(t("choose-leader") + MORE), null, WIDE, PartyNav.LeaderPick(nav, nav), clicks),
                    cancel,
                )
                return Screen(text(title), body(lines), buttons, 2, exit = null)
            }
            return confirmation(title, lines, label, home)
        }
        return when (val action = nav.action) {
            PartyAction.Leave -> {
                val title = t("title.leave", party.name)
                val lines = listOfNotNull(
                    text(title, TEXT),
                    when (leaving) {
                        is Leaving.Successor -> text(successor(leaving), TEXT)
                        is Leaving.Deleted -> text(deleted(leaving), TEXT)
                        else -> null
                    },
                )
                leaves(title, t("leave"), lines)
            }
            is PartyAction.Join, is PartyAction.Accept -> {
                val target = joining ?: (action as? PartyAction.Join)?.party ?: ""
                val title = t("title.join", target)
                // What they lose: the own party, and what becomes of it
                val lines = listOfNotNull(text(title, TEXT), leavingLine(party.name, leaving ?: Leaving.Nothing)?.let { text(it, TEXT) })
                leaves(title, fitted(t("join", target), t("join.short"), WIDE), lines)
            }
            PartyAction.Disband -> {
                // What matters before the click: the level is lost
                val title = t("title.disband", party.name)
                val lines = listOf(text(title, TEXT), text(deleted(Leaving.Deleted(party.name, party.level)), TEXT))
                confirmation(title, lines, t("disband"), home)
            }
            is PartyAction.Remove -> {
                val title = t("title.remove", action.name)
                confirmation(title, listOf(text(title, TEXT)), t("remove"), home)
            }
            is PartyAction.MakeLeader -> {
                // mcMMO only swaps the leader: the old one stays a member
                val title = t("title.make-leader", action.name)
                confirmation(title, listOf(text(title, TEXT), text(t("make-leader.about"), TEXT)), t("make-leader"), nav.back)
            }
            PartyAction.EndAlliance -> {
                val ally = party.ally ?: ""
                val title = t("title.end-alliance", ally)
                confirmation(title, listOf(text(title, TEXT), text(t("end-alliance.about", party.name, ally), TEXT)), t("end-alliance"), nav.back)
            }
            else -> confirmation(t("link.none"), emptyList(), t("accept"), nav.back)
        }
    }
}
