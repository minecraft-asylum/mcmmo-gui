# Texts from our pull requests on mcMMO

Until mcMMO ships them, the menus show the texts of three of our pull requests on mcMMO, in English and German only:

- [mcMMO-Dev/mcMMO#5358](https://github.com/mcMMO-Dev/mcMMO/pull/5358) (`guide-fixes`): English skill guides corrected, missing ones added.
- [#5357](https://github.com/mcMMO-Dev/mcMMO/pull/5357) (`german-translation`): the German translation updated.
- [#5359](https://github.com/mcMMO-Dev/mcMMO/pull/5359) (`german-guides`, on top of #5357): the German skill guides corrected.

All three branch off mcMMO's master `d3fc50d60` (2026-11-26, the 2.3.x line); their facts were checked against it.

**Where it lives.** `src/main/resources/upstream/locale_en_US.properties` and `locale_de.properties`, one per language:
for each key, `stock.<key>` (what mcMMO shows, which the pull request replaces) and `ours.<key>`. The rule is in
`UpstreamTexts.kt`, which `McmmoSource` asks wherever it reads a guide section, an ability's name or description, a
skill's name or its XP-gain line.

**The rule.** A key shows ours only while mcMMO shows exactly its stock text: its own bundled text, for German its
English where it has no German, or none at all. An admin's locale override therefore wins, and once mcMMO ships a pull
request and a server updates, mcMMO's text differs from the old stock and ours is no longer shown, without a code
change. Names (skills, abilities) are only filled where mcMMO has none in that language, never replaced: chat keeps
using mcMMO's names. Only from mcMMO 2.3.000; other languages are untouched. Only keys the menus show are taken.

**Regenerating**, after a pull request changes (from the repository root; the mcMMO clone is only read):

    java scripts/upstream-texts/Generate.java ~/forks/mcMMO

It reads `origin/<branch>` against the base, so fetch the fork first. `UpstreamTextsTest` then checks every stock text
against the mcMMO the plugin compiles against.

**When to remove.** Once mcMMO has shipped a pull request and the plugin compiles against that release,
`UpstreamTextsTest` fails for its keys: delete that language's file (and this script and `UpstreamTexts` once both are
gone). Nothing breaks if it stays longer, since mcMMO's newer text already wins; removing it is cleanup, and only
servers still on an older mcMMO stop getting ours.
