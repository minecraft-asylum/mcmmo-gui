# mcMMO GUI

In-game menus for mcMMO. Browse skills, abilities, guides and leaderboards in a proper window instead of chat. Drop-in: uses mcMMO's own permissions and language. Paper and Spigot, Java and Bedrock Edition. Free and open-source.

**Download:** [Modrinth](https://modrinth.com/plugin/mcmmo-gui) · [Hangar](https://hangar.papermc.io/minoneer/mcMMO-GUI) · [SpigotMC](https://www.spigotmc.org/resources/mcmmo-gui.141036/) · [GitHub Releases](https://github.com/minecraft-asylum/mcmmo-gui/releases)

View your mcMMO skills at a glance, explore detailed statistics and progression, read guides in-game, and compare your rank to others.
**mcMMO GUI** takes mcMMO's information from chat and puts it into Minecraft's own dialog screens. No resource pack, no client mod, and no chest GUIs.

![Overview of all mcMMO skills as a native Minecraft GUI](https://cdn.modrinth.com/data/cS7NoTsV/images/78469fdc9d018ca3229e71cbea3cbc1270f9c974.png)

- **Your skills at a glance.** A quick overview of all your skills and their levels.
- **Detailed information per skill.** Unlocked abilities, bonus effects, cooldowns, and your next goals.
- **XP events and perks where they apply.** A running XP event under your power level, since when and for which skills in its hover; on each skill's page what it gains right now, and your Luck, Fast Recovery and Endurance perks next to what they change.
- **Guides.** mcMMO's guide for each skill on one page, with a direct link to the mcMMO wiki for details.
- **Leaderboards.** Leaderboards for every skill, showing how you rank compared to others.
- **A single command.** Remember just one command: `/skills`.
- **mcMMO's commands.** Optionally re-routes mcMMO's commands for veterans who are used to them (e.g. `/mcstats`, `/mctop`, `/mcrank`, `/inspect`, `/mining`, …).
- **mcMMO's content.** Skill and ability names, guides and stats come from mcMMO's locale, including custom overrides.
- **21 languages.** Available in every language mcMMO supports, and automatically uses your server's mcMMO language. Single texts can be changed in `plugins/mcMMO-GUI/locale_override.properties` ([English reference](https://github.com/minecraft-asylum/mcmmo-gui/blob/main/src/main/resources/locales/locale_en_US.properties)).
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
- `/skills treasures` – what Fishing's Treasure Hunter can find at your rank, and how likely (Shake, Archaeology and Hylian Luck are on their skills' pages)
- `/skills settings` – your mcMMO switches: super abilities, skill messages, level-up sound, XP bars. mcMMO forgets them at logout; mcMMO GUI keeps them, also when changed with mcMMO's own commands, and puts them back quietly when you join. They are stored in the player's data on each server, so with several servers behind a proxy each server remembers its own.
- `/skills [player]` – shows another player's skills (requires mcMMO's `/inspect` permission). `top`, `treasures` and `settings` come first, so a player with one of those names is reached with `/inspect <name>`.
- `/skills update` – stages the latest version for the next server restart (console or `mcmmo-gui.update`)

**Permissions:** `mcmmo-gui.command` (everyone), `mcmmo-gui.update` (operators: update notices and `/skills update`).

**Configuration** (`plugins/mcMMO-GUI/config.yml`, takes effect after a restart)

| Option | Default | |
|---|---|---|
| `locale` | `auto` | Language of the menus. `auto` follows mcMMO's language; or e.g. `en_US`, `de`, `fr`. |
| `redirect-mcmmo-commands` | `true` | mcMMO's commands (`/mcstats`, `/mctop`, `/mcrank`, `/inspect`, `/mining`, …) open the menus; from mcMMO 2.3.000 also `/mmoxpbar` (Settings), alone, without arguments. `false`: they answer in chat, and only `/skills` opens the menus. |
| `icons` | `true` | Item icons next to the skill names (Java from 1.21.9; never on Bedrock). |
| `updates.check` | `true` | Checks Modrinth for new versions and tells operators on join. |
| `updates.auto-update` | `false` | Downloads new releases of the same major version automatically, installed at the next restart. |
| `updates.auto-update-delay` | `3d` | How long a release must be out before it's downloaded automatically. |

The plugin checks Modrinth for new versions (it can install them automatically if you enable it in the config) and reports anonymous usage statistics to [bStats](https://bstats.org/), which can be disabled in `plugins/bStats/config.yml`.

mcMMO GUI is an independent add-on, not made by the mcMMO team.

Built for and running on [Minecraft Asylum](https://minecraft-asylum.de/), our German survival server which has been running mcMMO since 2012.

## Building

`./gradlew build` builds `build/libs/mcMMO-GUI-<version>.jar`.

## License

GPL-3.0-only, like mcMMO. See [LICENSE](LICENSE).
