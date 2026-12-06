# Texts from our pull requests on mcMMO

Until mcMMO ships them, the menus show the texts of three of our pull requests on mcMMO, in English and German only:

- [mcMMO-Dev/mcMMO#5358](https://github.com/mcMMO-Dev/mcMMO/pull/5358) (`guide-fixes`): English skill guides corrected, missing ones added.
- [#5357](https://github.com/mcMMO-Dev/mcMMO/pull/5357) (`german-translation`): the German translation updated.
- [#5359](https://github.com/mcMMO-Dev/mcMMO/pull/5359) (`german-guides`, on top of #5357): the German skill guides corrected.

All three branch off mcMMO's master `d3fc50d60` (2026-11-26, the 2.3.x line); their facts were checked against it.

**Where it lives.** `src/main/resources/upstream/locale_en_US.properties` and `locale_de.properties`, one per language:
for each key, `stock.<key>` (what mcMMO shows, which the pull request replaces) and `ours.<key>`. The rule is in
`UpstreamTexts.kt`, which `McmmoSource` asks wherever it reads a guide, an ability's name or description, a skill's
name, its XP-gain line or its stat lines.

**The rule.** A key shows ours only while mcMMO shows exactly its stock text: its own bundled text, for German its
English where it has no German, or none at all. An admin's locale override therefore wins, and once mcMMO ships a pull
request and a server updates, mcMMO's text differs from the old stock and ours is no longer shown, without a code
change. A guide is decided as a whole: ours only while every section of it we have is stock, so an admin's override
of one section, or a mcMMO that shipped part of a pull request, keeps that guide entirely as mcMMO shows it. Names
(skills, abilities) and the labels and lines of the skill pages' stats are only filled where mcMMO has none in that
language, never replaced: chat keeps using mcMMO's names. Only from mcMMO 2.3.000; other languages are untouched.

**mcMMO's names.** Where the German pull request renames something mcMMO already has a German name for (Salvage's
Bergung, Rupture's Entzweiung, Superbrecher, Superangel, Fischers-Diät, Smelting's Die Kunst des Bergbaus), the menus
keep mcMMO's name, and so do the texts we bundle, so a page never shows one name in its title and another in its text.
The script changes those places by hand-written, reviewed adjustments (`ADJUSTMENTS` in `Generate.java`), with the
words around a name that takes another article or gender. It stops when an adjustment no longer fits the pull
request's text, and when a bundled text still uses one of the pull request's names; a stat line of a renamed ability
comes in only with an adjustment, and a text that is mcMMO's own once adjusted is left out. The pull requests keep
their names; once mcMMO ships them, its texts differ from stock and take over.

**Our shorter names.** Two skill names of the German pull request don't fit a skill button next to the level:
Armbrustschießen and Streitkolbenkampf. The menus call these skills Armbrust and Streitkolben, the weapons' names, and
the bundled texts do too: their names and the first section of their guides ("In diesem Skill geht es …", since
"Beim Armbrust" doesn't work). This is our choice, not the pull request's: mcMMO gets the long names, and the bundle
differs from the pull request here on purpose. The same reviewed adjustments do it (`Adjustment.shorter` in
`ADJUSTMENTS`, the names in `SHORTER_NAMES`), and the script stops when a bundled text still has a long name in any
case or inflection. Once mcMMO ships the pull request, its texts take over, so servers on that release show the long
names in the menus too. Like every name we bundle, they are only filled where mcMMO has none, so an admin's wins.

**No console warnings.** mcMMO's LocaleLoader warns in the console for each key it has no text for (2.3.000–2.3.002:
except keys containing "Guides"), and our texts bring keys a given mcMMO may lack: guide sections today, and stat
lines wherever the data comes from another release than the one running. `McmmoSource` reads them through
`LocaleKeys.read`, which looks where LocaleLoader looks (the admin's `locale_override.properties`, as mcMMO read it on
start or its last `/mcreloadlocale`, mcMMO's bundle of its locale, its English bundle), and reads a key it lacks as
`!key!`, without asking LocaleLoader. A later mcMMO's key or an admin's override
is found there, asked for, and wins as before. Only keys the menus show are taken; everything else the pull requests change (chat
messages, headers) is ignored.

**Regenerating**, after a pull request changes (from the repository root; the mcMMO clone is only read):

    java scripts/upstream-texts/Generate.java ~/forks/mcMMO

It reads `origin/<branch>` against that language's base (`Language.base` in the script, `BASE` for both today), so
fetch the fork first. The committed files come from there, the pull requests as mcMMO sees them. `--local` reads the
clone's own branches instead, to try commits not pushed yet: only where each holds everything `origin/<branch>` has,
and the generated files say how many commits weren't pushed. Run it without `--local` again before committing. `UpstreamTextsTest` then checks every stock text against the mcMMO the plugin compiles against.

**When to remove.** Once mcMMO has shipped a pull request and the plugin compiles against that release,
`UpstreamTextsTest` fails for its keys. Look at which language's pull request shipped:

- **Its own:** delete that language's file (and this script and `UpstreamTexts` once both are gone).
- **The English one, while the German ones are still open:** the German file fails too: 16 of its guide sections have
  mcMMO's English as their stock, or none where mcMMO has no such section (Crossbows, Maces, Spears and Tridents,
  Smelting 1–4, Swords 4), and the English pull request changes or adds these. Don't delete it: rebase
  `german-translation` and `german-guides` onto the release, set the German base to it, and run the script again.
  Until then, on servers with that release those German guides are mcMMO's as a whole, so none mixes our sections
  with the new English.

Nothing breaks if a file stays longer, since mcMMO's newer text already wins; removing it is cleanup, and only
servers still on an older mcMMO stop getting ours.
