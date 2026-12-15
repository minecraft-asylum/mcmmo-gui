package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.api.ChatAPI
import com.gmail.nossr50.api.ExperienceAPI
import com.gmail.nossr50.api.PartyAPI
import com.gmail.nossr50.config.ChatConfig
import com.gmail.nossr50.config.WorldBlacklist
import com.gmail.nossr50.datatypes.chat.ChatChannel
import com.gmail.nossr50.datatypes.party.Party
import com.gmail.nossr50.datatypes.party.PartyFeature
import com.gmail.nossr50.datatypes.party.ShareMode
import com.gmail.nossr50.datatypes.player.McMMOPlayer
import com.gmail.nossr50.mcMMO
import com.gmail.nossr50.util.Misc
import com.gmail.nossr50.util.player.UserManager
import com.gmail.nossr50.util.skills.SkillUtils
import com.gmail.nossr50.worldguard.WorldGuardManager
import com.gmail.nossr50.worldguard.WorldGuardUtils
import de.devsylum.mcmmogui.platform.Bedrock
import de.devsylum.mcmmogui.text.McmmoText
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.entity.Player
import java.util.Locale
import java.util.UUID
import java.util.logging.Logger

/**
 * Everything the party screens read of mcMMO, which keeps parties in memory: the viewer's thread, no database. Only what
 * mcMMO 2.2.040 has as well, the oldest mcMMO supported. Its party collections are read through [Snapshot], since on
 * Folia other regions change them meanwhile.
 *
 * Through mcMMO's API (PartyAPI, ChatAPI, ExperienceAPI) where it covers the read. The rest has no API: a player's
 * invitation, alliance offer and teleport record (McMMOPlayer), party settings and unlock levels (GeneralConfig), and
 * a party's level, XP, access and ally, read off the Party objects PartyAPI.getParties() hands out.
 */
class PartySource(
    private val logger: Logger,
    private val mcmmo: McmmoSource,
    /** When an offline member was last seen, null while not known: [LastSeen], which never reads player files on the main thread. */
    private val lastSeen: (UUID) -> Long? = { null },
    /** An online player's skin, for the heads (Platform.skin). */
    private val skin: (Player) -> Skin? = { null },
) {

    private val manager get() = mcMMO.p.partyManager
    private val config get() = mcMMO.p.generalConfig

    fun profile(player: Player): McMMOPlayer? = UserManager.getPlayer(player)

    /** The party link's rule: hidden without /party's permission or with mcMMO's party system off. */
    fun permitted(player: Player): Boolean = PartyAPI.isPartySystemEnabled() && player.hasPermission(Nodes.PARTY)

    /** A copy: on Folia other regions' threads create and disband parties meanwhile ([Snapshot]). */
    fun parties(): List<Party> = Snapshot.of { PartyAPI.getParties().toList() }

    /** By identity: Party.equals compares names, and a disbanded party's name may be taken again. */
    fun exists(party: Party): Boolean = parties().any { it === party }

    /** PartyAPI has no lookup by name, and filtering its list would copy mcMMO's matching rule. */
    fun byName(name: String): Party? = Snapshot.of { manager.getParty(name) }

    /** Whom a typed name means to mcMMO's commands. */
    fun matchedName(typed: String): String = mcmmo.matchedName(typed)

    /**
     * Whether mcMMO's `/party invite` sets [target]'s invitation: PartyInviteCommand's checks, mcMMO's own calls.
     * canInvite and isPartyFull are PartyManager's: PartyAPI has neither.
     */
    fun invites(player: Player, mmo: McMMOPlayer, target: Player): Boolean {
        val party = mmo.party ?: return false
        return may(player, "invite") && target != player && !PartyAPI.inSameParty(player, target) && manager.canInvite(mmo) &&
            !manager.isPartyFull(target, party)
    }

    fun taken(name: String): Boolean = byName(name) != null

    fun maxSize(): Int = PartyAPI.getMaxPartySize()

    fun unlock(feature: PartyFeature): Int = config.getPartyFeatureUnlockLevel(feature)

    /** Party.FriendlyFire: alliances are off while it is on. */
    fun friendlyFire(): Boolean = config.partyFriendlyFire

    private fun sub(player: Player, sub: String) = player.hasPermission("${Nodes.PARTY}.$sub")

    fun may(player: Player, sub: String) = sub(player, sub)

    private fun ptp(player: Player, node: String? = null) =
        player.hasPermission(Nodes.PTP) && (node == null || player.hasPermission("${Nodes.PTP}.$node"))

    fun leads(party: Party, player: Player) = party.leader.uniqueId == player.uniqueId

    fun visible(viewer: Player, other: Player?): Boolean = other != null && other.isOnline && viewer.canSee(other)

    /** An online member the viewer can see. */
    fun onlineMember(viewer: Player, uuid: UUID): Player? = Bukkit.getPlayer(uuid)?.takeIf { visible(viewer, it) }

    fun access(party: Party): Access = PartyRules.access(party.isLocked, party.password)

    /** ChatConfig: no API says whether party chat is on. */
    fun chatShown(player: Player): Boolean = player.hasPermission(Nodes.PARTY_CHAT) && optional("chat settings", true) {
        val chat = ChatConfig.getInstance()
        chat.isChatEnabled && chat.isChatChannelEnabled(ChatChannel.PARTY)
    }

    fun chatting(player: Player): Boolean = ChatAPI.isUsingPartyChat(player)

    /** WorldGuard's mcMMO flag and mcMMO's world blacklist, as PtpCommand asks them; no API has either. */
    fun teleportAllowedHere(player: Player): Boolean = optional("teleport restrictions", true) {
        val guarded = WorldGuardUtils.isWorldGuardLoaded() && !WorldGuardManager.getInstance().hasMainFlag(player)
        !guarded && !WorldBlacklist.isWorldBlacklisted(player.world)
    }

    /** mcMMO's own cooldown arithmetic (SkillUtils), not ours: no API reads party teleport cooldowns. */
    private fun secondsLeft(since: Long, cooldown: Int, player: Player): Int =
        if (cooldown <= 0 || since <= 0) 0 else SkillUtils.calculateTimeLeft(since * Misc.TIME_CONVERSION_FACTOR, cooldown, player).coerceAtLeast(0)

    fun hurt(mmo: McMMOPlayer, player: Player) = secondsLeft(mmo.recentlyHurt.toLong(), config.ptpCommandRecentlyHurtCooldown, player)

    fun teleportFacts(player: Player, mmo: McMMOPlayer, party: Party) = PartyRules.TeleportFacts(
        permitted = ptp(player, "send"),
        level = party.level,
        unlockLevel = unlock(PartyFeature.TELEPORT),
        allowedHere = teleportAllowedHere(player),
        hurt = hurt(mmo, player),
        cooldown = mmo.partyTeleportRecord?.let { secondsLeft(it.lastUse.toLong(), config.ptpCommandCooldown, player) } ?: 0,
    )

    /**
     * As PtpAcceptCommand checks world permissions, after it has removed the request: the requester [from] needs the
     * node of their own world and, coming from another one, of the accepter's.
     */
    fun acceptWorldAllowed(player: Player, from: Player): Boolean {
        if (!config.ptpCommandWorldPermissions || from.hasPermission("${Nodes.PTP}.world.all")) return true
        if (!from.hasPermission(worldNode(from.world))) return false
        return from.world == player.world || from.hasPermission(worldNode(player.world))
    }

    /** As PtpCommand.sendTeleportRequest checks world permissions, the target's included. */
    private fun worldAllowed(player: Player, target: Player): Boolean {
        if (!config.ptpCommandWorldPermissions || player.hasPermission("${Nodes.PTP}.world.all")) return true
        val targetWorld = target.world
        if (!target.hasPermission(worldNode(targetWorld))) return false
        return targetWorld == player.world || player.hasPermission(worldNode(targetWorld))
    }

    private fun worldNode(world: World) = "${Nodes.PTP}.world.${world.name}"

    /** The request the target holds names the viewer and hasn't expired. */
    fun waitingFor(player: Player, target: Player): Boolean {
        val record = UserManager.getPlayer(target)?.partyTeleportRecord ?: return false
        return record.requestor == player && !SkillUtils.cooldownExpired(record.timeout.toLong(), config.ptpCommandTimeout)
    }

    fun targetFacts(player: Player, uuid: UUID, name: String): PartyRules.TargetFacts {
        val target = onlineMember(player, uuid) ?: return PartyRules.TargetFacts(name, online = false)
        val record = UserManager.getPlayer(target)?.partyTeleportRecord
        return PartyRules.TargetFacts(
            name = target.name,
            online = true,
            accepts = record?.isEnabled ?: false,
            world = worldAllowed(player, target),
            waiting = waitingFor(player, target),
        )
    }

    fun asksFirst(target: Player): Boolean = UserManager.getPlayer(target)?.partyTeleportRecord?.isConfirmRequired ?: true

    /** Visible online members besides the viewer. */
    fun others(player: Player, party: Party): List<Player> = Snapshot.visible(party, player).filter { it != player }

    /** The tile's state, and the one other member online, to whom it teleports directly. */
    fun teleport(player: Player, mmo: McMMOPlayer, party: Party): Pair<Avail?, String?> {
        val facts = teleportFacts(player, mmo, party)
        val others = others(player, party)
        val single = others.singleOrNull()
        val target = single?.let { targetFacts(player, it.uniqueId, it.name) }
        val avail = PartyRules.teleport(facts, target, nobodyOnline = others.isEmpty())
        return avail to single?.name
    }

    fun teleportTargets(player: Player, mmo: McMMOPlayer, party: Party): List<TeleportTarget> {
        val facts = teleportFacts(player, mmo, party)
        return others(player, party).sortedBy { it.name.lowercase(Locale.ROOT) }.map { target ->
            val avail = PartyRules.teleport(facts, targetFacts(player, target.uniqueId, target.name)) ?: Avail.Ready
            TeleportTarget(target.name, target.uniqueId, avail, skin(target))
        }
    }

    // ---- the party as the screens show it

    fun info(viewer: Player, party: Party): PartyInfo {
        val leader = party.leader.uniqueId
        val range = config.partyShareRange
        val sharing = party.xpShareMode == ShareMode.EQUAL
        val now = System.currentTimeMillis()
        val members = Snapshot.members(party).map { (uuid, name) ->
            val self = uuid == viewer.uniqueId
            val online = if (self) viewer else onlineMember(viewer, uuid)
            // Read once: on Folia the member may change world on their own region's thread between two reads
            val at = online?.location
            val sameWorld = at != null && at.world == viewer.world
            val distance = if (sameWorld && !self) viewer.location.distance(at).toInt() else null
            PartyMember(
                uuid = uuid,
                name = online?.name ?: name,
                leader = uuid == leader,
                self = self,
                online = online != null,
                distance = distance,
                otherWorld = online != null && !sameWorld,
                offlineMillis = if (online == null) lastSeen(uuid)?.let { now - it } else null,
                shares = if (!sharing || online == null || self) null else distance != null && distance <= range,
                skin = online?.let(skin),
            )
        }
        val capped = party.hasReachedLevelCap()
        return PartyInfo(
            name = party.name,
            level = party.level,
            xp = if (capped) 0 else party.xp.toInt(),
            xpToNext = if (capped) 0 else party.xpToLevel,
            access = access(party),
            members = members,
            maxSize = maxSize(),
            ally = party.ally?.name,
            xpShare = sharing,
        )
    }

    fun entry(viewer: Player, party: Party, avail: Avail = Avail.Ready) = PartyEntry(
        name = party.name,
        leader = party.leader.playerName,
        level = party.level,
        members = party.members.size,
        online = Snapshot.visible(party, viewer).size,
        maxSize = maxSize(),
        password = party.isLocked && party.password != null,
        avail = avail,
    )

    /**
     * The ladder: every feature the viewer may use, with mcMMO's names. Party chat from level 0, as mcMMO behaves.
     * Only alliances have a description: the other names say what they are.
     */
    fun features(player: Player, level: Int, shown: List<Pair<PartyFeature, Int>> = shownFeatures(player)): List<Ability> = shown.map { (feature, unlock) ->
        val unlocked = level >= unlock
        Ability(
            name = featureName(feature),
            description = if (feature == PartyFeature.ALLIANCE) PartyScreens.t("alliance.text") else "",
            rank = if (unlocked) -1 else 0,
            maxRank = if (unlocked) 0 else 1,
            unlockLevel = unlock,
            nextLevel = null,
        )
    }

    /** Hidden: without the permission, or alliances while friendly fire is on. */
    fun shownFeatures(player: Player): List<Pair<PartyFeature, Int>> = buildList {
        if (chatShown(player)) add(PartyFeature.CHAT to 0)
        if (ptp(player)) add(PartyFeature.TELEPORT to unlock(PartyFeature.TELEPORT))
        if (!friendlyFire() && sub(player, "alliance")) add(PartyFeature.ALLIANCE to unlock(PartyFeature.ALLIANCE))
        if (sub(player, "xpshare")) add(PartyFeature.XP_SHARE to unlock(PartyFeature.XP_SHARE))
    }

    /**
     * The feature's name in mcMMO's locale, read through McmmoLocale like every other mcMMO text: no API names party
     * features. Item sharing isn't shown, so it has no McmmoText and keeps its enum name.
     */
    fun featureName(feature: PartyFeature): String = when (feature) {
        PartyFeature.CHAT -> McmmoText.PARTY_CHAT
        PartyFeature.TELEPORT -> McmmoText.PARTY_TELEPORT
        PartyFeature.ALLIANCE -> McmmoText.ALLIANCES
        PartyFeature.XP_SHARE -> McmmoText.XP_SHARING
        else -> null
    }?.get()?.trimEnd('.') ?: feature.name

    /** Null when auto-kick is off (AutoKick_Interval -1). */
    fun autoKickDays(): Int? = if (config.autoPartyKickInterval == -1) null else config.autoPartyKickTime

    // ---- the screens' views

    /** The ladder at level 0, with what the pitch named: alliances only matter once there is a party to ally. */
    fun noParty(player: Player, defaultName: String, pending: List<Pair<PendingKind, String>>, notices: List<Notice>): NoParty {
        val shown = shownFeatures(player).filter { it.first != PartyFeature.ALLIANCE }
        return NoParty(
            features = features(player, 0, shown),
            create = sub(player, "create"),
            defaultName = defaultName,
            open = if (sub(player, "join")) openParties(player, null).count { it.avail == Avail.Ready } else null,
            pending = pending,
            notices = notices,
        )
    }

    /** /party join lets mcmmo.bypass.partylimit into a full party, mcMMO's and the size listener's alike; /party accept doesn't. */
    fun bypassesLimit(player: Player): Boolean = player.hasPermission(Nodes.PARTY_SIZE_BYPASS)

    /** Open and password parties with someone online the viewer can see; full ones last, unless the viewer may join them anyway. */
    fun openParties(player: Player, own: Party?): List<PartyEntry> = parties()
        .filter { it !== own && (!it.isLocked || it.password != null) && Snapshot.visible(it, player).isNotEmpty() }
        .map { party ->
            val max = maxSize()
            val full = max >= 1 && party.members.size >= max && !bypassesLimit(player)
            entry(player, party, if (full) Avail.Greyed(PartyRules.full(party.name, party.members.size, max)) else Avail.Ready)
        }
        .sortedWith(compareBy<PartyEntry>({ it.avail != Avail.Ready }, { it.name.lowercase(Locale.ROOT) }))

    fun home(player: Player, mmo: McMMOPlayer, party: Party, pending: List<Pair<PendingKind, String>>, notices: List<Notice>): PartyHome {
        val info = info(player, party)
        val (teleport, direct) = teleport(player, mmo, party)
        val leads = leads(party, player)
        return PartyHome(
            party = info,
            features = features(player, party.level),
            invite = PartyRules.invite(sub(player, "invite"), leads, info.access, party.name, party.members.size, maxSize()),
            inviteHighlight = party.members.size == 1,
            chat = if (chatShown(player)) chatting(player) else null,
            teleport = teleport,
            teleportTo = direct,
            pending = pending,
            notices = notices,
            autoKickDays = autoKickDays(),
        )
    }

    /** What leaving [party] does: who leads it next (the earliest member to have joined), or that it is deleted. */
    fun leaving(player: Player, party: Party): Leaving {
        if (party.members.size <= 1) return Leaving.Deleted(party.name, party.level)
        if (!leads(party, player)) return Leaving.Nothing
        val (uuid, name) = Snapshot.members(party).first { it.first != player.uniqueId }
        return Leaving.Successor(onlineMember(player, uuid)?.name ?: name, onlineMember(player, uuid) != null)
    }

    /** "Choose a new leader »" before leaving: the successor is offline, the viewer may hand leadership on, and someone else is online. */
    fun chooseLeader(player: Player, party: Party, leaving: Leaving?): Boolean =
        leaving is Leaving.Successor && !leaving.online && leads(party, player) && sub(player, "owner") && others(player, party).isNotEmpty()

    fun invitation(player: Player, mmo: McMMOPlayer, invite: Party, invitedBy: String?, notices: List<Notice>): InvitationView {
        val current = mmo.party
        val leaving = current?.let { leaving(player, it) }
        val max = maxSize()
        val join = when {
            !sub(player, "accept") -> null
            max >= 1 && invite.members.size >= max -> Avail.Greyed(PartyRules.full(invite.name, invite.members.size, max))
            else -> Avail.Ready
        }
        return InvitationView(
            party = entry(player, invite),
            invitedBy = invitedBy,
            current = current?.name,
            leaving = leaving,
            join = join,
            chooseLeader = current != null && chooseLeader(player, current, leaving),
            notices = notices,
        )
    }

    fun offer(player: Player, mmo: McMMOPlayer, offer: Party, notices: List<Notice>): OfferView {
        val own = mmo.party!!
        val accept = PartyRules.acceptAlliance(
            permitted = sub(player, "alliance"),
            leads = leads(own, player),
            offerer = offer.name,
            exists = exists(offer),
            offererAllied = offer.ally != null && offer.ally !== own,
            ownAllied = own.ally != null,
            own = own.name,
            level = own.level,
            unlockLevel = unlock(PartyFeature.ALLIANCE),
        )
        return OfferView(entry(player, offer), own.name, accept, notices)
    }

    fun request(player: Player, mmo: McMMOPlayer, from: Player, notices: List<Notice>): RequestView {
        val record = mmo.partyTeleportRecord!!
        // Seconds until SkillUtils.cooldownExpired(timeout, ptpCommandTimeout) turns true, the check mcMMO's /ptp accept
        // makes: positive exactly while it is false. mcMMO shows no time left for a request, so it has no call for it;
        // SkillUtils.calculateTimeLeft would apply cooldown perks, which mcMMO doesn't apply to a request's timeout.
        val expires = (record.timeout + config.ptpCommandTimeout - System.currentTimeMillis() / Misc.TIME_CONVERSION_FACTOR).toInt().coerceAtLeast(0)
        val accept = acceptTeleport(player, mmo, from)
        return RequestView(from.name, expires, accept, notices)
    }

    fun acceptTeleport(player: Player, mmo: McMMOPlayer, from: Player): Avail? =
        PartyRules.acceptTeleport(ptp(player, "accept"), teleportAllowedHere(player), hurt(mmo, player), acceptWorldAllowed(player, from), from.name)

    /** A request that is still worth showing: not expired, from someone online the viewer sees, in their party. */
    fun validRequest(player: Player, mmo: McMMOPlayer): Player? {
        val record = mmo.partyTeleportRecord ?: return null
        val from = record.requestor ?: return null
        if (SkillUtils.cooldownExpired(record.timeout.toLong(), config.ptpCommandTimeout)) return null
        val party = mmo.party ?: return null
        return from.takeIf { visible(player, it) && party.hasMember(it.uniqueId) }
    }

    fun requestExpired(mmo: McMMOPlayer): Boolean {
        val record = mmo.partyTeleportRecord ?: return false
        return record.hasRequest() && SkillUtils.cooldownExpired(record.timeout.toLong(), config.ptpCommandTimeout)
    }

    /** Online players the viewer sees, not in the party, mcMMO's data loaded: nearest first, then A–Z. */
    fun candidates(player: Player, party: Party, invited: (UUID) -> Boolean, filter: String?): List<Candidate> = Bukkit.getOnlinePlayers()
        .filter { it != player && player.canSee(it) && !party.hasMember(it.uniqueId) && UserManager.getPlayer(it) != null }
        .filter { filter == null || it.name.contains(filter, ignoreCase = true) }
        .map { other ->
            // Read once, as in info
            val at = other.location
            val distance = if (at.world == player.world) player.location.distance(at).toInt() else null
            Candidate(other.name, other.uniqueId, distance, invited(other.uniqueId), skin(other))
        }
        .sortedWith(compareBy<Candidate>({ it.distance ?: Int.MAX_VALUE }, { it.name.lowercase(Locale.ROOT) }))

    fun card(player: Player, mmo: McMMOPlayer, party: Party, uuid: UUID, notices: List<Notice>): MemberCard? {
        val info = info(player, party)
        val member = info.members.firstOrNull { it.uuid == uuid } ?: return null
        val online = onlineMember(player, uuid)
        val leads = leads(party, player)
        val teleport = if (member.self) null else PartyRules.teleport(teleportFacts(player, mmo, party), targetFacts(player, uuid, member.name))
        val skills = skills(player, member.name)
        fun leaderOnly(sub: String) = when {
            member.self || !sub(player, sub) -> null
            !leads -> Avail.Greyed(PartyScreens.t("leader-only"))
            else -> Avail.Ready
        }
        return MemberCard(
            member = member,
            power = online?.let { optional("power levels", null) { ExperienceAPI.getPowerLevel(it) } },
            teleport = teleport,
            skills = skills,
            makeLeader = leaderOnly("owner"),
            remove = leaderOnly("kick"),
            autoKickDays = autoKickDays(),
            notices = notices,
        )
    }

    /** /inspect's rules, decided now: hidden without its permission, greyed with its other refusals. */
    private fun skills(player: Player, name: String): Avail? {
        if (name.equals(player.name, ignoreCase = true)) return Avail.Ready
        val decision = optional("inspect rules", null) { mcmmo.lookup(player, name).decision } ?: return null
        return when (decision) {
            is Peek.Decision.Shown -> Avail.Ready
            is Peek.Decision.Refused -> when (decision.why) {
                Peek.Refusal.NO_PERMISSION -> null
                Peek.Refusal.DOES_NOT_EXIST -> Avail.Greyed(McmmoText.DOES_NOT_EXIST.get())
                Peek.Refusal.OFFLINE -> Avail.Greyed(McmmoText.INSPECT_OFFLINE.get())
                Peek.Refusal.TOO_FAR -> Avail.Greyed(McmmoText.INSPECT_TOO_FAR.get())
            }
        }
    }

    fun settings(player: Player, mmo: McMMOPlayer, party: Party, notices: List<Notice>): SettingsView {
        val info = info(player, party)
        val leads = leads(party, player)
        val (bonus, upTo) = PartyRules.shareBonus(config.partyShareBonusBase, config.partyShareBonusIncrease, config.partyShareBonusCap)
        val record = mmo.partyTeleportRecord
        val here = teleportAllowedHere(player)
        val teleportLevel = unlock(PartyFeature.TELEPORT)
        val accessible = listOf("lock", "unlock", "password").any { sub(player, it) }
        return SettingsView(
            party = info,
            viewerLeads = leads,
            whoCanJoin = if (accessible) PartyRules.leaderSetting(true, leads) else null,
            rename = PartyRules.leaderSetting(sub(player, "rename"), leads),
            xpShare = PartyRules.leaderSetting(sub(player, "xpshare"), leads, party.level, unlock(PartyFeature.XP_SHARE)),
            xpShareBonus = bonus,
            xpShareUpTo = upTo,
            xpShareRange = config.partyShareRange.toInt(),
            alliance = PartyRules.alliance(sub(player, "alliance"), friendlyFire(), leads, party.level, unlock(PartyFeature.ALLIANCE)),
            teleports = record?.let { TeleportMode.of(it.isEnabled, it.isConfirmRequired) },
            // `acceptany` asks `acceptall`'s permission, as PtpCommand does
            teleportsAvail = record?.let {
                PartyRules.teleportMode(ptp(player, "toggle"), ptp(player, "acceptall"), it.isEnabled, it.isConfirmRequired, here, party.level, teleportLevel)
            },
            teleportsNext = record?.let { PartyRules.nextTeleportMode(it.isEnabled, it.isConfirmRequired, ptp(player, "toggle"), ptp(player, "acceptall")) },
            leave = sub(player, "quit"),
            disband = PartyRules.leaderSetting(sub(player, "disband"), leads),
            notices = notices,
        )
    }

    /**
     * Who can join. Invite only runs `party password clear` where a password is stored (which also locks), else
     * `party lock`; each option needs the permission of the command it runs.
     */
    fun access(player: Player, party: Party, notices: List<Notice>): AccessView {
        val leads = leads(party, player)
        val inviteOnlyNode = if (party.password != null) "password" else "lock"
        return AccessView(
            party = info(player, party),
            inviteOnly = PartyRules.leaderSetting(sub(player, inviteOnlyNode), leads),
            anyone = PartyRules.leaderSetting(sub(player, "unlock"), leads),
            password = PartyRules.leaderSetting(sub(player, "password"), leads),
            notices = notices,
        )
    }

    fun alliance(player: Player, party: Party, notices: List<Notice>): AllianceView {
        val leads = leads(party, player)
        val ally = party.ally
        val base = PartyRules.alliance(sub(player, "alliance"), friendlyFire(), leads, party.level, unlock(PartyFeature.ALLIANCE))
        val candidates = allyCandidates(player, party)
        val offer = if (base == Avail.Ready && candidates.isEmpty()) Avail.Greyed(PartyScreens.t("alliance.offer.none")) else base
        return AllianceView(info(player, party), ally?.let { entry(player, it) }, offer, base, notices)
    }

    /** Parties whose leader is online and visible. */
    fun allyCandidates(player: Player, party: Party): List<PartyEntry> = parties()
        .filter { it !== party && visible(player, Bukkit.getPlayer(it.leader.uniqueId)) }
        .map { entry(player, it, PartyRules.allyCandidate(it.name, it.level, unlock(PartyFeature.ALLIANCE), it.ally != null)) }
        .sortedWith(compareBy<PartyEntry>({ it.avail != Avail.Ready }, { it.name.lowercase(Locale.ROOT) }))

    // ---- the rest

    /** Floodgate's prefix for Bedrock names (".Name" on many servers). */
    fun floodgatePrefix(): String? = Bedrock.namePrefix()

    private val broken = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun <T> optional(what: String, fallback: T, read: () -> T): T = try {
        read()
    } catch (e: Exception) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    } catch (e: LinkageError) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    }
}
