# mcMMO GUI

**The modern interface for mcMMO.**

mcMMO GUI brings the complete mcMMO player experience into Minecraft's native menu screens, covering everything from skill progression, statistics and in-game guides to leaderboards and party management.

Built as an alternative to traditional chest GUIs and chat commands, this free and open-source mcMMO add-on integrates with your existing setup and automatically adapts to your server's language and compatible resource packs. Install it as-is or customize its appearance and behaviour to suit your server.

Available for Paper, Spigot and Folia, with native interfaces for both Java and Bedrock Edition. No client mods, mandatory resource packs or additional menu configuration required.

![mcMMO GUI skill overview with skill levels, rankings and active XP events](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/vanilla/vanilla-02-skills-mining-tooltip.jpg)

## Why mcMMO GUI?

- **Purpose-built menus.** Minecraft's native dialog screens provide space for detailed statistics, readable guides, clearly labelled buttons and intuitive navigation.
- **More accessible gameplay and progression.** mcMMO has a wealth of abilities, bonuses and progression mechanics that players may never discover. The menus make these visible, helping newcomers learn the game and experienced players find their next goal.
- **Automatic integration with your server.** The menus follow your existing mcMMO settings, permissions, language and custom translations. Resource packs and configurable colours let you extend your server's visual identity to mcMMO.
- **No setup required, customization optional.** Every menu is ready to use after installation. No additional configuration, client mods or mandatory resource packs required.
- **Native interfaces for Java and Bedrock.** Java players use Minecraft's dialog screens, while Bedrock players access mcMMO through native forms. Both editions receive an interface suited to their client.

## Everything mcMMO, in one place

The entire interface is accessible through `/skills`, with connected menus for all aspects of mcMMO.

- **Skills, statistics and progression:** Browse skill levels, XP, ranks, unlocked abilities, bonuses and cooldowns. See exactly what your next upgrade unlocks and what it takes to get there.
- **In-game skill guides:** Explore skill mechanics and abilities without leaving Minecraft, with links to the mcMMO wiki for further reading.
- **Leaderboards and player profiles:** Browse individual skill rankings and overall power levels, inspect other players and compare your progress.
- **Full party management:** Create and join parties, manage invitations, browse members and open parties, request teleports, configure XP sharing and manage alliances.
- **Persistent player settings:** Manage personal mcMMO preferences directly from the menus and retain them across sessions.

The menus also reflect your server's active XP events, player perks, treasure probabilities, hardcore mechanics and other enabled mcMMO features.

| Skill progression | In-game guides |
|---|---|
| ![Mining skill progression, abilities, bonuses and upcoming unlocks](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/vanilla/vanilla-03-mining.jpg) | ![Detailed mcMMO Mining guide inside Minecraft](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/vanilla/vanilla-04-mining-guide.jpg) |
| **Leaderboards** | **Party management** |
| ![mcMMO power level leaderboard](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/vanilla/vanilla-06-leaderboard-power-level.jpg) | ![mcMMO party management with members, party progression and invitations](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/vanilla/vanilla-11-party-home.jpg) |

**[See mcMMO GUI in action in one minute](https://youtu.be/CU2kazK-keU)**

## Customization and server integration

### Resource packs and colours

One of the biggest advantages of using Minecraft's native menus is that their appearance is not tied to the plugin. Regular resource packs can change the look of the entire interface, including dialog backgrounds, fonts and item textures. This works with both server and player resource packs. If your server already has a custom visual identity, you can extend it to mcMMO without designing and maintaining a separate set of menus. Text and accent colours can be configured directly in the plugin to complement your resource pack.

| Custom medieval theme | Excalibur | Dark Smooth GUI |
|---|---|---|
| ![mcMMO GUI with a custom medieval RPG resource pack](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/themes/medieval-skills-en.jpg) | ![mcMMO GUI with Excalibur and Simplified Chinese localization](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/themes/excalibur-skills-zh_CN.jpg) | ![mcMMO GUI with the Dark Smooth GUI resource pack](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/themes/dark-skills-en.jpg) |

*The same skill overview with different resource packs, colours and languages, without changing the menu layout.*

Without a resource pack, the menus retain the familiar vanilla Minecraft appearance.

### Language and translations

mcMMO GUI is fully translated into 14 languages and supports every language available in mcMMO.

By default, the menus follow your server's mcMMO language, including any custom skill names, ability descriptions and translations you have configured. You can also customize the interface texts independently.

We have updated outdated mcMMO skill guides and filled gaps in the original translations. Your server's custom translations always take precedence.

### Integration with mcMMO

The menus respect your existing mcMMO permissions, skill settings and party restrictions. There is no separate permission system or set of gameplay settings to maintain.

Familiar mcMMO commands such as `/mcstats`, `/mctop`, `/mcrank`, `/inspect`, `/mining` and `/party` open their corresponding menus by default.

New players only need to learn `/skills`, while experienced mcMMO players can continue using the commands they already know. If you prefer to keep the original chat interface alongside the menus, command redirection can be disabled.

## Native Java and Bedrock support

Bedrock support is built into mcMMO GUI. When players connect through Geyser, the plugin presents the mcMMO interface using native Bedrock forms.

Players can access their skills, progression, guides, leaderboards, parties and personal settings regardless of which edition they use. No additional client-side installation is required.

| Bedrock skill overview | Bedrock skill details |
|---|---|
| ![mcMMO skill overview in native Bedrock forms through Geyser](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/full/05-skill-overview-bedrock.png) | ![mcMMO skill details on Bedrock Edition](https://raw.githubusercontent.com/minecraft-asylum/mcmmo-gui/main/docs/images/full/06-skill-detail-bedrock.png) |

## Installation and requirements

1. Download mcMMO GUI.
2. Place the plugin in your server's `plugins` folder.
3. Restart your server and open `/skills`.

No configuration is required. The plugin automatically integrates with your existing mcMMO installation.

**Requirements**

- Paper 1.21.7+, Spigot 1.21.6+ or Folia 1.21.8+
- mcMMO 2.2.040+
- Optionally Geyser for Bedrock Edition support

Java item icons and player heads are available from Minecraft 1.21.9.

Commands, permissions and configuration options are [below](#commands).

## Commands

`/skills` (aliases `/mcgui`, `/skill`)
- `/skills` – opens the skill overview
- `/skills [skill]` – opens a skill's details page
- `/skills top [skill]` – opens a leaderboard
- `/skills settings` – opens your mcMMO settings. Unlike in mcMMO, they are kept when you log out.
- `/skills inspect [player]` – shows another player's skills (requires mcMMO's `/inspect` permission)
- `/skills party` – opens the party screens (requires mcMMO's `/party` permission)
- `/skills update` – stages the latest version for the next server restart (console or `mcmmo-gui.update`)

## Permissions

`mcmmo-gui.command` (everyone), `mcmmo-gui.update` (operators: update notices and `/skills update`).

## Configuration

`plugins/mcMMO-GUI/config.yml`, takes effect after a restart.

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

## Customization in detail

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

## Free and open-source

We originally developed mcMMO GUI for [Minecraft Asylum](https://minecraft-asylum.de/), our survival server where mcMMO has been part of the player experience since 2012. mcMMO has an incredible amount of depth, but much of it is hidden behind commands and documentation. We wanted to make that depth accessible to our players through an interface built into Minecraft itself.

mcMMO GUI is completely free and open-source under the GPL-3.0 license.

*mcMMO GUI is an independent add-on for mcMMO.*

## Translating

The menus' own texts are in `src/main/resources/locales/locale_<language>.properties`. Names that mcMMO defines (skills, abilities, stats, guides, party features) come from mcMMO's locale, so a wrong one belongs there. Until mcMMO fixes it, a correction can go into `src/main/resources/upstream/locale_<language>.properties`; it only replaces mcMMO's stock text, so a server's own override still wins.

## Building

`./gradlew build` builds `build/libs/mcMMO-GUI-<version>.jar`.

## License

GPL-3.0. See [LICENSE](LICENSE).
