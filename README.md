<div align="center">

# Better Leveling

**Server-side levels, daily challenges and cosmetics for NeoForge and Fabric.**

![Minecraft versions](https://img.shields.io/badge/minecraft-1.21%20--%201.21.11-62B47A)
![Loaders](https://img.shields.io/badge/loader-NeoForge%20%7C%20Fabric-F16436)
![Server-side](https://img.shields.io/badge/side-server--side-4FACFE)
[![License](https://img.shields.io/badge/license-MIT-lightgrey)](LICENSE)
[![Build](https://github.com/sennecools/Better-Leveling/actions/workflows/build.yml/badge.svg)](https://github.com/sennecools/Better-Leveling/actions/workflows/build.yml)

</div>

Levels, XP, daily challenges and cosmetics for your Minecraft server. Players progress by playing and unlock rewards
along the way, all through simple chest menus.

**Minecraft 1.21 to 1.21.11** · **NeoForge and Fabric** · **Java 21** · Server-only (no client install needed)

## Features

- **100 levels** with a new star rank every 10 levels.
- **XP from playing:** logins, active (non-AFK) time, mining and combat, with daily caps to limit grinding.
- **Daily challenges:** three a day plus a bonus, with rerolls.
- **Cosmetics:** titles, badges, name gradients, particle trails, level-up effects and join, leave and death messages.
- **Level rewards:** cosmetics, coins, extra claim chunks and extra homes.
- **Fully configurable:** XP values, level curve, challenges, rewards and the cosmetic catalog.

On Fabric, names in chat and the tab list are not decorated, and placed block and spawner detection is less exact.

## Commands

| Command | What it does |
|---|---|
| `/level` | Your level, XP and next reward |
| `/dailies` | Today's challenges, rerolls and tracking |
| `/wardrobe` | Buy and equip cosmetics |
| `/level perks audit [player]` | Check granted chunk perks |
| `/level perks reconcile [player]` | Re-apply chunk perks |
| `/leveladmin addxp <player> <amount>` | **Admin:** give XP |
| `/leveladmin setlevel <player> <level>` | **Admin:** set a level |
| `/leveladmin grantcosmetic <player> <id>` | **Admin:** give a cosmetic |
| `/leveladmin resetdailies <player>` | **Admin:** reset today's challenges |
| `/betterleveling reload` | **Admin:** reload the config |

Admin commands and checking other players need operator level 2. On NeoForge, permission mods such as LuckPerms can
control the `betterleveling.*` nodes.

## Optional Integrations

Every integration is optional and can be switched off in the config.

- **[SimpleEconomy](https://github.com/sennecools/SimpleEconomy) 2.0.0+:** coin rewards, buying cosmetics and paid rerolls. Without it, rerolls are free.
- **FTB Quests:** XP for quests and quests from your current progress as bonus challenges.
- **FTB Chunks:** extra claim and force-loaded chunks as you level.
- **FTB Essentials:** extra homes as you level.
- **Cobblemon:** XP and challenges for Pokémon.
- **[Better TabList](https://github.com/sennecools/Better-TabList):** show level, star, title and badge in the tab list.
- **[Better-RTP](https://github.com/sennecools/Better-RTP):** higher levels get shorter teleport cooldowns.

An integration needs a compatible build of that mod for your version and loader. The server log lists what is active.

## Installation & Configuration

1. Put the JAR for your loader and Minecraft version in `mods/`. Fabric also needs [Fabric API](https://modrinth.com/mod/fabric-api).
2. Start the server once to create `config/betterleveling/config.json`.
3. Edit it, then run `/betterleveling reload` (`integrations` and `storage` changes need a restart).

NeoForge on 1.21.1 must be 21.1.234 or newer.

Player data is saved per world in `<world>/data/betterleveling/`. Back it up with the server stopped.

Chunks granted through FTB Chunks stay with the player if you remove Better Leveling. Extra homes do not.

## Building

With Java 21, run `./gradlew :1.21.1-neoforge:build` (or any `<version>-<loader>` target). JARs end up in
`versions/<target>/build/libs/`.

Other mods can read player levels through the `com.betterleveling.api` package.

## License

[MIT](LICENSE)
