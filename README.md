<!-- github-only -->
<div align="center">

# Better Leveling

**Levels, daily challenges and cosmetics for NeoForge and Fabric servers.**

[![Minecraft versions](https://img.shields.io/badge/minecraft-1.21%20--%201.21.11-62B47A)](https://github.com/sennecools/Better-Leveling)
[![Loaders](https://img.shields.io/badge/loader-NeoForge%20%7C%20Fabric-F16436)](https://github.com/sennecools/Better-Leveling)
![Side](https://img.shields.io/badge/side-server--side-4FACFE)
[![License](https://img.shields.io/badge/license-MIT-lightgrey)](LICENSE)
[![Build](https://github.com/sennecools/Better-Leveling/actions/workflows/build.yml/badge.svg)](https://github.com/sennecools/Better-Leveling/actions/workflows/build.yml)

</div>

<!-- /github-only -->
Better Leveling adds a progression system to your server. Players earn XP by playing, work through daily challenges and
unlock rewards and cosmetics as they level up. Everything is a chest menu.

**Minecraft 1.21 to 1.21.11** · **NeoForge and Fabric** · **Java 21** · Server-side, no client install needed

## Features

- **100 levels**, with a new star rank every 10 levels.
- **XP from playing:** logins, active (non-AFK) time, mining and combat, with daily caps to limit grinding.
- **Daily challenges:** three a day plus a bonus, with one free daily reroll and paid rerolls after it.
- **Cosmetics:** titles, badges, name gradients, particle trails, level-up effects and join, leave and death messages.
- **Level rewards:** cosmetics, coins, extra claim chunks and extra homes.
- **Configurable:** XP values, the level curve, challenges, rewards and the cosmetic catalog are all in the config.

On Fabric, names in chat and the tab list are not decorated, and detection of placed blocks and spawners is less exact.

## Screenshots

| Level menu | Level and XP |
|:-:|:-:|
| ![Level menu with the wardrobe entry highlighted](docs/screenshots/level-menu.png) | ![Level and total XP tooltip on the player head](docs/screenshots/level-profile.png) |

| Wardrobe | Daily challenges |
|:-:|:-:|
| ![Wardrobe with an owned cosmetic tag](docs/screenshots/level-wardrobe.png) | ![Daily challenges with a progress and reward tooltip](docs/screenshots/level-daily-challenges.png) |

## Commands

| Command | What it does |
|---|---|
| `/level` | Your level, XP and next reward |
| `/today` | Today's summary: daily claim, streak, remaining XP and challenges |
| `/dailies` | Today's challenges, rerolls and tracking |
| `/wardrobe` | Buy and equip cosmetics |
| `/level perks audit [player]` | Check granted chunk perks |
| `/level perks reconcile [player]` | Re-apply chunk perks |
| `/leveladmin addxp <player> <amount>` | **Admin:** give XP |
| `/leveladmin setlevel <player> <level>` | **Admin:** set a level |
| `/leveladmin grantcosmetic <player> <id>` | **Admin:** give a cosmetic |
| `/leveladmin resetdailies <player>` | **Admin:** reset today's challenges |
| `/betterleveling reload` | **Admin:** reload the config |

Admin commands and checking other players need operator level 2. On NeoForge, LuckPerms and similar mods can control
the `betterleveling.*` permission nodes.

## Installation

1. Put the JAR for your loader and Minecraft version in `mods/`. Fabric also needs [Fabric API](https://modrinth.com/mod/fabric-api).
2. Start the server once to create `config/betterleveling/config.json`.
3. Edit it, then run `/betterleveling reload`. Changes to `integrations` and `storage` need a restart.

NeoForge on 1.21.1 must be 21.1.234 or newer.

Player data is saved per world in `<world>/data/betterleveling/`. Back it up with the server stopped.

Chunks granted through FTB Chunks stay with the player if you remove Better Leveling. Extra homes do not.

## Optional Integrations

Every integration can be switched off in the config. Each one needs a compatible build of that mod for your version
and loader, and the server log lists which are active.

- **[SimpleEconomy](https://modrinth.com/mod/simple-economies) 2.0.0 or newer:** coin rewards, buying cosmetics and paid rerolls. Without it, rerolls are free.
- **FTB Quests:** XP for quests, and quests from your current progress as bonus challenges.
- **FTB Chunks:** extra claim and force-loaded chunks as you level.
- **FTB Essentials:** extra homes as you level.
- **Cobblemon:** XP and challenges for Pokémon.
- **[Better TabList](https://modrinth.com/mod/better-tablist):** show level, star, title and badge in the tab list.
- **[Better-RTP](https://github.com/sennecools/Better-RTP):** higher levels get shorter teleport cooldowns.

## Support

Bug reports and ideas go to the [issue tracker](https://github.com/sennecools/Better-Leveling/issues). Please include your
Minecraft version, loader and `latest.log`.

## Related Mods

Part of a small set of server-side mods that work alone and pick each other up when installed together:
[SimpleEconomy](https://modrinth.com/mod/simple-economies) for money and shops,
[Better-RTP](https://github.com/sennecools/Better-RTP) for random teleports,
[Better Discord Link](https://github.com/sennecools/Better-Discord-Link) for the Discord bridge and
[Better TabList](https://modrinth.com/mod/better-tablist) for the tab list.

<!-- modrinth-end -->

## Building

With Java 21, run `./gradlew :1.21.1-neoforge:build` (or any `<version>-<loader>` target). JARs end up in
`versions/<target>/build/libs/`.

Other mods can read player levels through the `com.betterleveling.api` package.

## License

[MIT](LICENSE)
