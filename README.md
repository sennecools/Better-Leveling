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

## Compatibility

| | What you need |
|---|---|
| **Side** | Server only. Players can join with a vanilla client. |
| **Minecraft** | 1.21 to 1.21.11, with a separate JAR for each version and loader |
| **NeoForge** | On Minecraft 1.21.1, use NeoForge 21.1.234 or newer |
| **Fabric** | Fabric Loader 0.16.9 or newer and [Fabric API](https://modrinth.com/mod/fabric-api) |
| **Java** | 21 |

On Fabric, names in chat and the tab list are not decorated, and detection of placed blocks and spawners is less exact.

## Features

- **100 levels**, with a new star rank every 10 levels.
- **XP from playing:** logins, active (non-AFK) time, mining and combat, with daily caps to limit grinding.
- **Daily challenges:** three a day plus a bonus, with one free daily reroll and paid rerolls after it.
- **Cosmetics:** titles, badges, name gradients, particle trails, level-up effects and join, leave and death messages.
- **Level rewards:** cosmetics, coins, extra claim chunks and extra homes.
- **Configurable:** XP values, the level curve, challenges, rewards and the cosmetic catalog are all in the config.

## Screenshots

| Level menu | Level and XP |
|:-:|:-:|
| ![Level menu with the wardrobe entry highlighted](docs/screenshots/level-menu.png) | ![Level and total XP tooltip on the player head](docs/screenshots/level-profile.png) |

| Wardrobe | Daily challenges |
|:-:|:-:|
| ![Wardrobe with an owned cosmetic tag](docs/screenshots/level-wardrobe.png) | ![Daily challenges with a progress and reward tooltip](docs/screenshots/level-daily-challenges.png) |

## Installation

1. Put the JAR for your loader and Minecraft version in the server's `mods/` folder. On Fabric, add Fabric API too.
2. Start the server once. This creates `config/betterleveling/config.json`.
3. Edit that file if you want to change anything, then run `/betterleveling reload`.

The defaults work without any changes.

## Configuration

`config/betterleveling/config.json` only needs the settings you want to change. Anything you leave out keeps its default.
This example is a complete, working file that uses the default values:

```json
{
  "configVersion": 1,
  "xp": {
    "globalDailyCap": 400,
    "sourceDailyCaps": {
      "ACTIVE_TIME": 120,
      "MINING": 60,
      "COMBAT": 60
    },
    "activeTime": {
      "intervalMinutes": 5,
      "xpPerInterval": 5,
      "afkTimeoutSeconds": 180
    }
  },
  "daily": {
    "resetZone": "UTC",
    "picksPerDay": 3,
    "freeRerollsPerDay": 1,
    "rerollsPerDay": 1,
    "rerollPrice": 5000
  },
  "presentation": {
    "deathMessages": true,
    "levelUpFireworks": true,
    "trails": true
  },
  "integrations": {
    "simpleEconomy": true,
    "ftbQuests": true,
    "ftbChunks": true,
    "ftbEssentialsHomes": true,
    "cobblemon": true
  }
}
```

| Key | What it does |
|---|---|
| `configVersion` | Version of the file format. Leave it at `1`. |
| **`xp`** | How players earn XP |
| `globalDailyCap` | Most XP a player can earn per day. Daily challenges and the bonus do not count towards it. |
| `sourceDailyCaps` | Most XP per day from one source. If you raise a reward, raise its cap too. |
| `ACTIVE_TIME`, `MINING`, `COMBAT` | Daily caps for playing without being AFK, mining and killing mobs |
| `activeTime` | XP for time spent playing |
| `intervalMinutes` | Active minutes needed for each payout, from 1 to 60 |
| `xpPerInterval` | XP per payout |
| `afkTimeoutSeconds` | Seconds without activity before a player counts as AFK, from 30 to 3600 |
| **`daily`** | Daily challenges |
| `resetZone` | Time zone that decides when a new day starts, such as `UTC` or `America/New_York` |
| `picksPerDay` | Challenges per day, from 1 to 9. The bonus challenge is extra. |
| `freeRerollsPerDay` | Free rerolls per day |
| `rerollsPerDay` | Extra rerolls after the free ones, paid if SimpleEconomy is active |
| `rerollPrice` | Price of a paid reroll in the smallest currency unit. With SimpleEconomy's default 2 decimals, `5000` is 50.00 coins. |
| **`presentation`** | What players see |
| `deathMessages` | Show death message cosmetics |
| `levelUpFireworks` | Launch fireworks on level-up for players with a level-up effect equipped |
| `trails` | Show particle trails |
| **`integrations`** | Turn support for other mods on or off. A mod that is not installed is skipped. |
| `simpleEconomy` | Coin rewards, buying cosmetics and paid rerolls |
| `ftbQuests` | XP and bonus challenges from FTB Quests |
| `ftbChunks` | Extra claim and force-loaded chunks |
| `ftbEssentialsHomes` | Extra homes |
| `cobblemon` | XP and challenges for Pokémon |

Good to know:

- Keep the file plain JSON, without comments or trailing commas.
- Objects are merged with the defaults, but a list such as `milestones` or `templates` replaces the whole default list.
- `/betterleveling reload` rejects a file with mistakes, shows the error and keeps the old settings.
- If the file has a mistake when the server starts, Better Leveling stays off. Check the log, fix the file and restart.
- Changes to `integrations` and `storage` need a restart.
- The generated file also has the level curve, rewards, challenges, cosmetics and storage. Delete the file and restart to
  get the defaults back.

## Commands and Permissions

| Command | What it does | Who can use it | NeoForge permission |
|---|---|---|---|
| `/level` | Your level, XP and next reward | Everyone | `betterleveling.level` |
| `/today` | Today's summary: daily claim, streak, remaining XP and challenges | Everyone | `betterleveling.today` |
| `/dailies` | Today's challenges, rerolls and tracking | Everyone | `betterleveling.dailies` |
| `/wardrobe` | Buy and equip cosmetics | Everyone | `betterleveling.wardrobe` |
| `/level perks audit` | Check your granted chunk perks | Everyone | `betterleveling.perks.self` |
| `/level perks reconcile` | Re-apply your chunk perks | Everyone | `betterleveling.perks.self` |
| `/level perks audit <player>` | Check another player's chunk perks | Operators | `betterleveling.perks.others` |
| `/level perks reconcile <player>` | Re-apply another player's chunk perks | Operators | `betterleveling.perks.others` |
| `/leveladmin addxp <player> <amount>` | Give XP | Operators | `betterleveling.admin` |
| `/leveladmin setlevel <player> <level>` | Set a level | Operators | `betterleveling.admin` |
| `/leveladmin grantcosmetic <player> <id>` | Give a cosmetic | Operators | `betterleveling.admin` |
| `/leveladmin resetdailies <player>` | Reset today's challenges | Operators | `betterleveling.admin` |
| `/betterleveling reload` | Reload the config | Operators | `betterleveling.reload` |

Operators need permission level 2 or higher. On NeoForge, LuckPerms and similar mods can change who has each permission.
Fabric has no permission nodes, so the "Who can use it" column always applies.

The operator commands also work from the server console, without the `/`.

## Player Data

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
