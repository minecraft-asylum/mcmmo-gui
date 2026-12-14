# mcMMO GUI

In-game menus for mcMMO. Browse skills, abilities, guides and leaderboards in a proper window instead of chat. Drop-in: uses mcMMO's own permissions and language. Paper and Spigot, Java and Bedrock Edition. Free and open-source.

**Download:** [Modrinth](https://modrinth.com/plugin/mcmmo-gui) · [Hangar](https://hangar.papermc.io/minoneer/mcMMO-GUI) · [SpigotMC](https://www.spigotmc.org/resources/mcmmo-gui.141036/) · [GitHub Releases](https://github.com/minecraft-asylum/mcmmo-gui/releases)

View your mcMMO skills at a glance, explore detailed statistics and progression, read guides in-game, and compare your rank to others.
**mcMMO GUI** takes mcMMO's information from chat and puts it into Minecraft's own dialog screens. No resource pack, no client mod, and no chest GUIs.

![Overview of all mcMMO skills as a native Minecraft GUI](https://cdn.modrinth.com/data/cS7NoTsV/images/78469fdc9d018ca3229e71cbea3cbc1270f9c974.png)

- **Your skills at a glance.** A quick overview of all your skills and their levels.
- **Detailed information per skill.** Unlocked abilities, bonus effects, cooldowns, hardcore death penalties, and your next goals.
- **Guides.** mcMMO's guide for each skill on one page, with a direct link to the mcMMO wiki for details.
- **Leaderboards.** Leaderboards for every skill, showing how you rank compared to others.
- **Parties.** Create, join and run your mcMMO party: invitations, open parties, teleports, party chat, XP sharing and alliances.
- **A single command.** Remember just one command: `/skills`.
- **mcMMO's commands.** Optionally re-routes mcMMO's commands for veterans who are used to them (e.g. `/mcstats`, `/mctop`, `/mcrank`, `/inspect`, `/mining`, …).
- **mcMMO's content.** Skill and ability names, guides and stats come from mcMMO's locale, including custom overrides. Where mcMMO's guides are outdated or its texts untranslated, mcMMO GUI fills in corrected ones.
- **14 languages.** Fully translated in 14, available in every language mcMMO supports, and automatically uses your server's mcMMO language. Texts can be customized in `plugins/mcMMO-GUI/locale_override.properties` ([all keys](https://github.com/minecraft-asylum/mcmmo-gui/blob/main/src/main/resources/locales/locale_en_US.properties)). Skill names, descriptions and guides come from mcMMO and follow its locale overrides.
- **Bedrock Edition support.** Players get the same screens as native forms (via Geyser).
- **Free.** The plugin is completely free and open-source under GPLv3.

![Detailed information about the mcMMO Mining skill with sub-skills, level and stats](https://cdn.modrinth.com/data/cS7NoTsV/images/2271c3a88d90a4cfe4f0f957315f7d4df3318331.png)

**Video:** [mcMMO GUI in one minute](https://youtu.be/CU2kazK-keU) (YouTube)

**Requirements:** Paper 1.21.7+ or Spigot 1.21.6+ and mcMMO 2.2.040+. (Icons and player heads from Minecraft 1.21.9.)

**Installation:** put the jar into `plugins/` and restart.

**Commands:** `/skills` (aliases `/mcgui`, `/skill`)
- `/skills` – opens the skill overview
- `/skills [skill]` – opens a skill's details page
- `/skills top [skill]` – opens a leaderboard
- `/skills settings` – opens your mcMMO settings. Unlike in mcMMO, they are kept when you log out.
- `/skills inspect [player]` – shows another player's skills (requires mcMMO's `/inspect` permission)
- `/skills party` – opens the party screens (requires mcMMO's `/party` permission)
- `/skills update` – stages the latest version for the next server restart (console or `mcmmo-gui.update`)

**Permissions:** `mcmmo-gui.command` (everyone), `mcmmo-gui.update` (operators: update notices and `/skills update`).

**Configuration** (`plugins/mcMMO-GUI/config.yml`, takes effect after a restart)

| Option | Default | |
|---|---|---|
| `locale` | `auto` | Language of the menus. `auto` follows mcMMO's language; or e.g. `en_US`, `de`, `fr`. |
| `redirect-mcmmo-commands` | `true` | mcMMO's commands (`/mcstats`, `/mctop`, `/mcrank`, `/inspect`, `/mmoxpbar`, `/mining`, `/party`, …) open the menus. `false`: they work as in mcMMO. |
| `party` | `true` | The party screens. `false`: no party menu, and `/party` works as in mcMMO. |
| `fix-party-size-counting` | `true` | Offline members count toward mcMMO's `Party.MaxSize`, also for `/party join` and `/party accept`, and a failed join keeps you in your old party. Applies with `party: false` too. `false`: as in mcMMO. |
| `icons` | `true` | Item icons next to the skill names (Java from 1.21.9; never on Bedrock). |
| `colors.text`, `.highlight`, `.link`, `.soft`, `.spotlight`, `.numbers` | `white`, `gold`, `"#8FD8F0"`, `gray`, `gold`, `gray` | Text colours, by what they mark: plain text; the one thing to look at on a screen (next upgrade); clickable text; labels, details and separators; above highlight, the few things that should stand out from all else (XP event, an invitation waiting); the levels on the overview's skill tiles. A name or `"#RRGGBB"`, e.g. to match a resource pack that restyles the dialogs. Java only: Bedrock keeps the defaults. |
| `updates.check` | `true` | Checks Modrinth for new versions (Hangar until the Modrinth listing is approved) and informs operators on join. |
| `updates.auto-update` | `false` | Downloads new releases automatically, installed at the next restart. |
| `updates.auto-update-delay` | `3d` | How long a release must be out before it's downloaded automatically. |

The plugin checks Modrinth for new versions (Hangar until the Modrinth listing is approved; it can install them automatically if you enable it in the config) and reports anonymous usage statistics to [bStats](https://bstats.org/), which can be disabled in `plugins/bStats/config.yml`.

mcMMO GUI is an independent add-on, not made by the mcMMO team.

Built for and running on [Minecraft Asylum](https://minecraft-asylum.de/), our German survival server which has been running mcMMO since 2012.

## Customization

- **Colours.** The `colors` options in `config.yml` set the text colours by what they mark (see the table above). Java only: Bedrock players keep the defaults.
- **Look.** The menus are Minecraft's own dialog screens, so a resource pack that restyles Minecraft's menus restyles them too: buttons (`textures/gui/sprites/widget/button*.png`), the background over the world (`textures/gui/inworld_menu_background.png`) and tooltips (`textures/gui/sprites/tooltip/`). If the pack makes the background lighter or darker, match `colors` to it.
- **Texts.** The menus' own texts can be replaced in `plugins/mcMMO-GUI/locale_override.properties` ([all keys](https://github.com/minecraft-asylum/mcmmo-gui/blob/main/src/main/resources/locales/locale_en_US.properties)). Skill names, descriptions and guides come from mcMMO and follow mcMMO's locale overrides.
- **Less.** `redirect-mcmmo-commands: false` leaves mcMMO's commands as they are, so only `/skills` opens the menus. `party: false` turns the party screens off, and `/party` answers in chat as in mcMMO.

### Quick Actions key and Esc menu

Minecraft has two spots where a server can offer its own menu: the Quick Actions key (G by default) and a button in the Esc menu. mcMMO GUI doesn't take either. Each is one spot for the whole server, and many servers put their own hub menu there, which can link to `/skills`, `/skills party` and the rest. Both spots also hold dialogs that are loaded at startup and are the same for every player, so they can't show a player's skills, only a button that runs `/skills`: one extra click. And with more than one dialog in a spot, the client shows a list first.

If you want it anyway, a small datapack does it, for Minecraft 1.21.6 and later. Put the folder into `world/datapacks/` and restart the server.

`skills-menu/pack.mcmeta`:

```json
{"pack": {"description": "/skills on the Quick Actions key and in the Esc menu", "pack_format": 80, "supported_formats": [80, 999], "min_format": 80, "max_format": 999}}
```

`skills-menu/data/server/dialog/skills.json` (the title is also the button's label in the Esc menu; more buttons go into `actions`, e.g. `/skills party`):

```json
{
  "type": "minecraft:multi_action",
  "title": "mcMMO",
  "columns": 1,
  "actions": [
    {"label": "Skills", "action": {"type": "run_command", "command": "/skills"}}
  ]
}
```

`skills-menu/data/minecraft/tags/dialog/quick_actions.json` for the key and `skills-menu/data/minecraft/tags/dialog/pause_screen_additions.json` for the Esc menu, either or both:

```json
{"values": ["server:skills"]}
```

## Translating

The menus' own texts are in `src/main/resources/locales/locale_<language>.properties`. Names that mcMMO defines (skills, abilities, stats, guides, party features) come from mcMMO's locale, so a wrong one belongs there. Until mcMMO fixes it, a correction can go into `src/main/resources/upstream/locale_<language>.properties`; it only replaces mcMMO's stock text, so a server's own override still wins.

## Building

`./gradlew build` builds `build/libs/mcMMO-GUI-<version>.jar`.

## License

GPL-3.0. See [LICENSE](LICENSE).
