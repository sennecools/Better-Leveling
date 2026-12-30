<!-- github-only -->
<div align="center">

# Better Leveling

**Levels, daily challenges and cosmetics for NeoForge and Fabric servers.**

[![CI](https://github.com/sennecools/Better-Leveling/actions/workflows/ci.yml/badge.svg)](https://github.com/sennecools/Better-Leveling/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/sennecools/Better-Leveling?label=version&color=blue)](https://github.com/sennecools/Better-Leveling/releases)

[![Minecraft 1.21 to 1.21.11](https://img.shields.io/badge/minecraft-1.21%20--%201.21.11-62B47A)](#compatibility)
[![Loaders: NeoForge and Fabric](https://img.shields.io/badge/loader-NeoForge%20%7C%20Fabric-F16436)](#compatibility)
[![Side: server](https://img.shields.io/badge/side-server--side-4FACFE)](#compatibility)
[![License: MIT](https://img.shields.io/badge/license-MIT-lightgrey)](LICENSE)

</div>

<!-- /github-only -->
Better Leveling adds a progression system to your server. Players earn XP by playing, work through daily challenges and
unlock rewards and cosmetics as they level up. Players use chest menus, so nobody has to install a client mod.

## Screenshots

![Tracked daily challenge on the boss bar and a chat name with a badge, title and gradient](docs/screenshots/level-in-game.png)

| Level menu | Today |
|:-:|:-:|
| ![Level menu showing the cosmetics unlocked at the next milestone](docs/screenshots/level-menu.png) | ![Today menu with completed challenges, bonus status and rerolls left](docs/screenshots/level-today.png) |

| Daily challenges | Wardrobe |
|:-:|:-:|
| ![Daily challenges with a tooltip showing progress, reward and tier](docs/screenshots/level-daily-challenges.png) | ![Wardrobe with owned, equipped and locked titles](docs/screenshots/level-wardrobe.png) |

Taken with Better Leveling 1.3.0 on Minecraft 1.21.1, using the default config and no optional mods.

## Compatibility

| | What you need |
|---|---|
| **Side** | Server only. Players can join with a vanilla client. |
| **Minecraft** | 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10 and 1.21.11, with a separate JAR for each version and loader |
| **NeoForge** | The NeoForge line for your Minecraft version. On 1.21.1, use 21.1.234 or newer. |
| **Fabric** | Fabric Loader 0.16.9 or newer and [Fabric API](https://modrinth.com/mod/fabric-api) |
| **Java** | 21 |

On Fabric, names in chat and the tab list are not decorated, and detection of placed blocks and spawners is less exact.

## Features

- **100 levels**, with a new star rank every 10 levels.
- **XP from playing:** logins, active (non-AFK) time, mining and combat, with daily caps to limit grinding.
- **Daily challenges:** three a day plus a bonus, in medium, hard and expert tiers with their own rewards. One free
  reroll a day, and paid rerolls after it.
- **One daily overview:** `/today` shows the login claim and streak, the XP you can still earn and today's challenges.
- **Cosmetics:** titles, badges, name gradients, chat colors, name plates, particle trails, level-up effects and join,
  leave and death messages.
- **Level rewards:** cosmetics, coins, extra claim chunks and extra homes.
- **Level-ups:** a typed title, a chat line, a sound and fireworks. With Better-UI 4.2.0 or newer on NeoForge, an
  animation above the crosshair replaces the title. It uses the colours of the equipped level-up effect and, on
  milestone levels, shows what you earned; levels divisible by 25 get the bigger version.
- **Configurable:** XP values, the level curve, challenges, rewards and the cosmetic catalog are all in the config.

## Quickstart

1. Put the JAR for your loader and exact Minecraft version in the server's `mods/` folder. Its name looks like
   `betterleveling-<loader>-<minecraft version>-<mod version>.jar`. On Fabric, add Fabric API too.
2. Start the server once. This creates `config/betterleveling/config.json`. The defaults work without any changes.
3. Join and run `/level` for your progress, `/today` for the daily overview or `/wardrobe` for cosmetics.
4. To change something, edit the config and run `/betterleveling reload` as an operator.

## Configuration

`config/betterleveling/config.json` only needs the settings you want to change. Anything you leave out keeps its default.
The one exception is a file without `daily.tierRewards`, which uses the
[daily rewards from before 1.2.0](#updating-from-110-or-older).

### Common settings

This example is a complete, working file that uses the default values:

```json
{
  "configVersion": 1,
  "xp": {
    "globalDailyCap": 650,
    "sourceDailyCaps": {
      "ACTIVE_TIME": 120,
      "MINING": 60,
      "COMBAT": 60,
      "DAILY_CHALLENGE": 300,
      "DAILY_BONUS": 100
    },
    "activeTime": {
      "intervalMinutes": 5,
      "xpPerInterval": 5,
      "afkTimeoutSeconds": 180
    },
    "dailyBonusXp": 100
  },
  "daily": {
    "resetZone": "UTC",
    "picksPerDay": 3,
    "freeRerollsPerDay": 1,
    "rerollsPerDay": 1,
    "rerollPrice": 5000,
    "bonusCoins": 15000,
    "tierRewards": {
      "medium": { "xp": 50, "coins": 7500 },
      "hard": { "xp": 90, "coins": 15000 },
      "expert": { "xp": 160, "coins": 30000 }
    }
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
| `DAILY_CHALLENGE`, `DAILY_BONUS` | Daily caps for challenge XP and bonus XP |
| `activeTime` | XP for time spent playing |
| `intervalMinutes` | Active minutes needed for each payout, from 1 to 60 |
| `xpPerInterval` | XP per payout |
| `afkTimeoutSeconds` | Seconds without activity before a player counts as AFK, from 30 to 3600 |
| `dailyBonusXp` | XP for the daily bonus |
| **`daily`** | Daily challenges |
| `resetZone` | Time zone that decides when a new day starts, such as `UTC` or `America/New_York` |
| `picksPerDay` | Challenges per day, from 1 to 9. The bonus challenge is extra. |
| `freeRerollsPerDay` | Free rerolls per day |
| `rerollsPerDay` | Extra rerolls after the free ones, paid if SimpleEconomy is active |
| `rerollPrice` | Price of a paid reroll in the smallest currency unit. With SimpleEconomy's default 2 decimals, `5000` is 50.00 coins. |
| `bonusCoins` | Coins for the daily bonus, in the smallest currency unit |
| `tierRewards` | XP and coins per challenge tier. Each tier you list needs both. A tier you leave out pays `xp.dailyChallengeXp` and `daily.challengeCoins`. |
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

### Custom XP values

XP is set per block and per mob, by ID. Merged into your file, this example raises diamond ore to 12 XP, gives XP for
amethyst clusters, gives 3 XP for hostile mobs that are not listed and turns off XP for endermen:

```json
{
  "configVersion": 1,
  "xp": {
    "mining": {
      "blocks": {
        "minecraft:diamond_ore": 12,
        "minecraft:deepslate_diamond_ore": 12,
        "minecraft:amethyst_cluster": 2
      }
    },
    "combat": {
      "hostileDefaultXp": 3,
      "entities": {
        "minecraft:enderman": 0
      }
    }
  }
}
```

### Custom daily challenges

Challenges are the entries of the `daily.templates` list. This is one entry, to add to the list in your generated file:

```json
{
  "id": "deep_treasure",
  "type": "MINE_BLOCK",
  "target": "#minecraft:diamond_ores,minecraft:ancient_debris",
  "amount": 12,
  "weight": 5,
  "description": "Mine 12 diamond ore or ancient debris",
  "tier": "expert",
  "minLevel": 30,
  "maxLevel": 100
}
```

| Key | What it does |
|---|---|
| `id` | Unique name for the challenge |
| `type` | What to do, such as `CRAFT_ITEM`, `OBTAIN_ITEM`, `MINE_BLOCK`, `KILL_MOB` or `ACTIVE_TIME` |
| `target` | `*` for anything, or a comma-separated list of IDs and `#tags`. Lists and tags work for items, blocks and mobs. For `KILL_MOB`, `*` means any hostile mob. |
| `amount` | How many are needed |
| `weight` | Chance of being picked compared to the other challenges |
| `description` | Text players see |
| `tier` | Optional. `medium`, `hard` or `expert`, which sets the reward. The default is `medium`. |
| `minLevel`, `maxLevel` | Optional. Lowest and highest player level that can get this challenge. |

- The daily picks go through the tiers in order: medium, hard, expert, then medium again. If a tier has nothing left for
  the player's level, the pick comes from another tier.
- If too few challenges fit a player's level, that player gets fewer that day.
- Rerolling a challenge gives another one of the same tier. If there is none, the reroll is not charged or counted.
- IDs and tags the server does not know are skipped with a warning in the log. A challenge with no known target left is
  not used.
- Challenges that were already handed out keep their target and reward until the next day. To apply a change right away,
  run `/leveladmin resetdailies <player>`. This is refused once any of that player's challenges today, including the
  bonus, has paid out.

### Updating from 1.1.0 or older

An update never changes your config file. The rewards, challenges, level rewards and cosmetics in it stay as they are, and
challenges without a `tier` count as medium. Without `daily.tierRewards`, reward settings missing from the file also keep
their old defaults.

To use the new defaults, make a backup of the file, change what you want and run `/betterleveling reload`:

- **Rewards:** copy `globalDailyCap`, `DAILY_CHALLENGE`, `DAILY_BONUS`, `dailyBonusXp`, `bonusCoins` and `tierRewards` from
  the [example above](#common-settings).
- **Challenges:** remove `daily.templates` from the file. This also removes challenges you added yourself. Update the
  rewards too, because without `tierRewards` every tier pays the same.
- **Cosmetics:** remove both `cosmetics` and `progression.milestones` from the file. This also removes your own cosmetics
  and level rewards. To keep them, add the entries you want from a newly generated file instead.

Players do not get new level rewards for levels they already passed, except chat colors and name plates that unlock by
level (see below). Operators can hand out a cosmetic with `/leveladmin grantcosmetic <player> <id>`.

### Updating from 1.3.0 or older

A config file without its own `cosmetics.catalog` offers the new chat colors and name plates right away. A file that has
the list needs the new entries in it. Copy the ones with `"category": "CHAT_COLOR"` and `"category": "NAME_PLATE"` from a
newly generated file, or write your own:

```json
{"id": "chat_sky", "category": "CHAT_COLOR", "displayName": "Sky Text", "price": 0, "requiredLevel": 20,
 "text": "", "colors": [10213631], "resourceId": ""},
{"id": "plate_amethyst", "category": "NAME_PLATE", "displayName": "Amethyst Plate", "price": 0, "requiredLevel": 40,
 "text": "", "colors": [5910448, 11832575], "resourceId": ""}
```

- A chat color takes one color, or two for a blend. A name plate takes two: the plate and its border.
- With `price` 0 it unlocks at `requiredLevel`. With a price it is sold in the wardrobe from that level.
- An id named in the `cosmeticIds` of any milestone does not unlock by level. Only that milestone hands it out.
- Players who already passed the level get a level unlock the next time they join, without a message. A milestone they
  already passed is not handed out again: use `/leveladmin grantcosmetic <player> <id>`.
- Players see name plates with Better-UI 4.2.0 or newer, and only on NeoForge with `presentation.nameTags` on.
- Better-UI users need 4.2.0 or newer to see the two new wardrobe tabs.

### Going back to 1.3.0

**Before you install 1.4.0**, stop the server and back up both:

- the config, `config/betterleveling/config.json`
- the database, `<world>/data/betterleveling/leveling.sqlite`, with its `-wal` and `-shm` files if they exist

Version 1.3.0 does not know chat colors and name plates. If either of the following is left, it cannot start Better
Leveling for the whole server. To go back, stop the server and do both before you start 1.3.0:

1. Remove every entry with `"category": "CHAT_COLOR"` or `"category": "NAME_PLATE"` from the config. A file generated by
   1.4.0 has these too. Also remove their ids from every `cosmeticIds` list in `progression.milestones`.
2. Remove the equipped chat colors and name plates from the database:

   ```sql
   DELETE FROM cosmetics_loadout WHERE category IN ('CHAT_COLOR', 'NAME_PLATE');
   ```

Owned cosmetics can stay in `cosmetics_owned`. Unequipping in game is not enough on its own, because the config entries
have to go too. Restoring both backups also works, but loses the progress made since the update.

### Good to know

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
| `/leveladmin resetdailies <player>` | Reset today's challenges, if none has paid out yet | Operators | `betterleveling.admin` |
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

## Building from Source

You need a Java 21 JDK. Every target is named `<minecraft version>-<loader>`, such as `1.21.1-neoforge` or
`1.21.11-fabric`.

```sh
git clone https://github.com/sennecools/Better-Leveling.git
cd Better-Leveling

# Build and test one target, then check its JAR
./gradlew :1.21.1-neoforge:build
python3 scripts/verify_jars.py 1.21.1-neoforge

# Build and test all 24 targets, then check every JAR
./gradlew build
python3 scripts/verify_jars.py
```

JARs end up in `versions/<target>/build/libs/`. Use the one without `-sources` in its name. `verify_jars.py` needs
Python 3.11 or newer.

[CI](https://github.com/sennecools/Better-Leveling/actions/workflows/ci.yml) runs the same build, tests and checks for
all 24 targets and keeps the JARs as a build artifact.

## API

Other mods can read player progression through the `com.betterleveling.api` package. The API is read-only and safe to
call from any thread:

```java
int level = BetterLevelingAPI.getProgressionView(playerId)
        .map(PlayerProgressionView::level)
        .orElse(0);
```

The result is empty when Better Leveling is not running or the player has never joined this world.

## License

[MIT](LICENSE)
