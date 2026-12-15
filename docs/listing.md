# Listing text (Modrinth, Hangar, SpigotMC)

Keep in step with README.md.

Title: **mcMMO GUI**
Summary: A comprehensive, customizable mcMMO GUI with native Minecraft menus for skills, progression, guides, leaderboards and parties. Free and open-source, for Java and Bedrock Edition.

---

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

See the [GitHub README](https://github.com/minecraft-asylum/mcmmo-gui) for commands, permissions and configuration options.

## Free and open-source

We originally developed mcMMO GUI for [Minecraft Asylum](https://minecraft-asylum.de/), our survival server where mcMMO has been part of the player experience since 2012. mcMMO has an incredible amount of depth, but much of it is hidden behind commands and documentation. We wanted to make that depth accessible to our players through an interface built into Minecraft itself.

mcMMO GUI is completely free and open-source under the GPL-3.0 license.

*mcMMO GUI is an independent add-on for mcMMO.*
