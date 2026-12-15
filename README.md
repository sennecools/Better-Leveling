# Better Leveling

Server-side levels, daily challenges, cosmetics and level perks for **Minecraft 1.21 through 1.21.11 on NeoForge and
Fabric**. Vanilla clients can join: every menu is a vanilla chest screen and clients install nothing.

## Features

- Levels 1–100 by default, with a star rank every 10 levels.
- XP from logins, active (non-AFK) play, mining, combat, daily challenges and, optionally, FTB Quests and Cobblemon.
  Each source has a daily cap, and there is a global daily cap.
- Daily challenges with automatic bonus choices.
- Titles, badges, name gradients, particle trails, join, leave and death messages, and level-up effects.
- Level milestones that unlock cosmetics, pay coins and add claim chunks, force-loaded chunks or homes.
- SQLite storage and a small read-only Java API.

## Requirements

- Minecraft 1.21 through 1.21.11
- One of these loaders:
  - **NeoForge** for your Minecraft version (21.0.x for 1.21, 21.1.x for 1.21.1, and so on up to 21.11.x). Minecraft
    1.21.1 needs 21.1.234 or newer.
  - **Fabric Loader** 0.16.9 or newer, with [Fabric API](https://modrinth.com/mod/fabric-api)
- Java 21

SQLite is bundled privately, so it does not clash with other mods that ship their own SQLite driver (such as GriefLogger).

### Optional mods

| Mod | Adds | Without it | API checked against |
|---|---|---|---|
| [SimpleEconomy](https://github.com/sennecools/SimpleEconomy) 2.0.0+ | Coin rewards, cosmetic shop, paid rerolls | No coins, no cosmetic purchases, rerolls are free | 2.0.0 |
| FTB Quests | Quest XP and quest bonus challenges | Generic bonus challenge | 2101.1.41 |
| FTB Chunks | Extra claim and force-load chunks from levels | No chunk perks | 2101.1.14, 2101.1.20, 2101.1.21, 2101.1.24, 2101.1.25 |
| FTB Essentials | Extra homes from levels | No home perks | 2101.1.9, 2101.1.10 |
| Cobblemon | Pokémon XP and challenges | Pokémon challenges are never picked | 1.7.3+1.21.1 |

Install each mod's own dependencies as usual. An integration is only available if the other mod has a build for your
loader and Minecraft version. Integrations are optional at runtime: if another version has an incompatible API, that
integration is switched off with a warning in the log. Integrations are checked by the classes and method signatures
they use, never by version number: the home perk is enabled for any FTB Essentials build whose home limit method has
the expected shape and receives the hook.

## Setup

1. Put the jar for your loader and Minecraft version, `betterleveling-<loader>-<minecraft-version>-1.0.0.jar`, in the
   server's `mods` folder.
2. Start the server once. This writes `config/betterleveling/config.json`.
3. Check the log for which integrations are active.
4. Edit the config, then run `/betterleveling reload`. Changes under `integrations` and `storage` need a restart.

Player data is stored per world in `<world>/data/betterleveling/leveling.sqlite`. Back it up with the world, with the
server stopped. A database upgraded by a newer version of the mod cannot be opened by an older one.

If the mod cannot start (for example because of an invalid config), the server still starts, the error is logged and
commands reply that Better Leveling is unavailable.

## Commands

| Command | What it does | Permission node | Default |
|---|---|---|---|
| `/level` | Level, XP, today's XP and next milestone | `betterleveling.level` | Everyone |
| `/dailies` | Progress, rerolls and boss bar tracking | `betterleveling.dailies` | Everyone |
| `/wardrobe` | Buy and equip cosmetics, personal display toggles | `betterleveling.wardrobe` | Everyone |
| `/level perks audit` / `reconcile` | Check or re-apply your own chunk perks | `betterleveling.perks.self` | Everyone |
| `/level perks audit <player>` / `reconcile <player>` | The same for another player | `betterleveling.perks.others` | Operators |
| `/leveladmin addxp <player> <amount>` | Add XP, ignoring daily caps | `betterleveling.admin` | Operators |
| `/leveladmin setlevel <player> <level>` | Set the level and reset XP within it | `betterleveling.admin` | Operators |
| `/leveladmin grantcosmetic <player> <id>` | Give a cosmetic | `betterleveling.admin` | Operators |
| `/leveladmin resetdailies <player>` | Discard today's challenges (XP caps are not refunded) | `betterleveling.admin` | Operators |
| `/betterleveling reload` | Reload the config | `betterleveling.reload` | Operators |

On NeoForge the nodes use the NeoForge permission API, so permission mods can override them. On Fabric there are no
permission nodes: the defaults above always apply. Operator means permission level 2; the console may run the admin
commands. `<player>` is an online name or a last known name.

## Gameplay

### XP (default values)

| Source | XP | Daily cap |
|---|---|---|
| Login | 20 once a day | 20 |
| Active play | 5 per 5 minutes | 120 |
| Mining listed ores | 1–15 per block | 60 |
| Combat | 2 per hostile mob, more for listed mobs | 60 |
| FTB quest | 2–25 by quest depth | 160 |
| Daily challenge | 35 each | 105 |
| Daily bonus | 60 | 60 |
| Cobblemon | 2–20 per action | 100 |
| **All sources together** | | **400** |

- Only survival and adventure mode count; in creative or spectator the dailies menu and the tracked challenge boss bar
  show "Progress paused". Spawner and trial spawner mobs give nothing. Fabric detects these and placed
  blocks approximately; see [Fabric differences](#fabric-differences).
- Blocks placed by players give no mining XP or mining progress. This memory is limited and is cleared on restart.
- Each FTB quest pays XP once per player, to the online members of the completing team. The first 10 quests of a day
  pay 100%, the next 10 pay 50%, the next 10 pay 20%, and further quests pay nothing.
- Active time starts when the player turns their camera or interacts, then pauses after 180 seconds without either. Movement alone earns no time.

### Daily challenges

Each day a player gets 3 regular challenges, assigned automatically, plus the daily bonus. There is nothing to buy or
accept.

- With FTB Quests, the bonus is offered as **up to 3 quests from the player's current quest frontier** (quests that
  are visible, unlocked and not finished).
- **The first completed bonus choice pays.** The other choices then close.
- With no available quest, or without FTB Quests, there is one generic bonus challenge instead.
- Rerolls work on any unfinished challenge, including bonus choices, until a bonus has been completed. Regular and
  bonus challenges **share one daily reroll limit** (default 1) and price. Progress on a rerolled challenge is lost.

The day changes at midnight in `daily.resetZone` (default UTC). This also resets the XP caps.

### Perks (default milestones)

Milestones are every 5 levels. They add 2 claim chunks every 10 levels, 1 force-loaded chunk every 20 levels and
1 home every 25 levels, and pay `level × 1000` coin minor units when SimpleEconomy is active. Coins that would have
been paid while the economy integration was off are not paid later.

Chunk perks are added on top of the extra chunks a player already has in FTB Chunks. They are written into FTB
Chunks' data, so **removing Better Leveling leaves the granted chunks in place**. The home bonus disappears with the
mod.

## Configuration

`config/betterleveling/config.json`:

| Section | Controls |
|---|---|
| `progression` | `maxLevel`, XP curve, star tiers, milestones (coins, cosmetics, chunks, homes) |
| `xp` | Daily caps, XP per source, mining and mob tables, Cobblemon values |
| `daily` | Reset time zone, challenge count, rerolls, prices, coin rewards, challenge templates |
| `cosmetics` | The cosmetic catalog: id, category, price, required level, text, colors, particle or sound |
| `presentation` | Name tags, tab list, messages, level-up effects, trails, action bar, boss bar |
| `integrations` | Turn each optional integration off |
| `storage` | Database queue, timeouts and XP history retention |

Common settings:

| Key | Default | Meaning |
|---|---|---|
| `xp.globalDailyCap` | 400 | XP per player per day from all sources |
| `daily.picksPerDay` | 3 | Regular challenges, 1–9 |
| `daily.rerollsPerDay` | 1 | Shared reroll limit |
| `daily.rerollPrice` | 10000 | Minor units; free without SimpleEconomy |
| `daily.challengeCoins`, `daily.bonusCoins` | 0 | Coins paid per completed challenge |
| `daily.questChallengeWeight` | 15 | `0` disables quest bonuses; other values do not change the odds |
| `daily.bonusPrice` | 25000 | Unused; the bonus is free |

Editing notes:

- Money values are SimpleEconomy minor units (whole numbers).
- Missing keys take their default. Unknown keys are ignored with a warning. An existing file is never rewritten.
- Lists (templates, milestones, star tiers, catalog) **replace** the default list. Objects (caps, mining blocks,
  mob XP) are **merged** with the defaults, so deleting a default entry has no effect. Set a mob to `0` to disable
  it. A default mining block cannot be removed or set to `0`; set the `MINING` daily cap to `0` to turn mining XP off.
- The curve from level `L` to `L+1` is `curveBase + curveLinear·L + curveQuadraticPermille·L²/1000`, rounded down.
- `starTiers` must have exactly `maxLevel / levelsPerStar + 1` entries. If you lower `maxLevel`, also check the
  milestones and each cosmetic's `requiredLevel`.
- You need at least `picksPerDay + 1` templates that do not depend on another mod.
- A cosmetic with price `0` is not for sale.
- A failed reload keeps the previous config and reports the problem.

## Limitations

- Menus and messages are English only.
- Join, leave and death messages are added next to the vanilla lines; they do not replace them.
- Trails support simple particle types only.
- Name gradients apply only when no other mod has changed the player's displayed name.
- Quest bonus choices are fixed when the day is generated or rerolled; quests unlocked later are not added.
- There is no import from other leveling mods.

### Fabric differences

Fabric lacks some of the game events NeoForge provides, so these behave differently:

- **Names are not decorated.** Stars, titles, badges and name gradients do not appear on names in chat or the tab
  list, including in join, leave and death messages. `presentation.nameTags` and `presentation.tabListNames` have no
  effect. Titles, badges and gradients can still be bought and equipped, and the API returns them.
- **Crafting and pickup progress** comes from vanilla item statistics, summed per item and reported up to a second
  later. Crafting counts only in menus with a crafting result slot, such as the inventory and crafting table.
- **Partial pickups and your own drops** are approximate. Picking up part of a stack can count the whole stack. A
  dropped item that despawns or merges can cancel a real pickup of the same item, and a drop the mod has lost track of
  can count as new.
- **Player-placed blocks** are detected by comparing the 3×3×3 area around a right-clicked block face. Blocks placed
  outside it or in other ways can give mining XP; unrelated blocks that change inside it can give none.
- **Spawner mobs** are guessed from position: a mob that appears or loads near a spawner gives nothing, even if it
  came from elsewhere. This is kept in memory only, never saved on the mob, so a spawner mob that has moved away and
  is loaded again can give XP.

## API

`com.betterleveling.api` gives other server mods a read-only view of a player. There is no Maven artifact yet, so
compile against the mod jar for your target (on Fabric Loom, use `modCompileOnly`):

```groovy
compileOnly files('libs/betterleveling-neoforge-1.21.1-1.0.0.jar')
```

```java
BetterLevelingAPI.getProgressionView(player.getUUID())
        .ifPresent(view -> LOGGER.info("{} level {}", view.formattedStar(), view.level()));
```

| Field | Meaning |
|---|---|
| `uuid` | Player |
| `level` | Current level |
| `xp`, `xpForNextLevel` | XP into the level and XP needed; `xpForNextLevel` is `0` at max level |
| `star`, `starIcon` | Star rank and its symbol |
| `title`, `badge` | Equipped text, or empty |
| `nameGradientRgb` | RGB color stops, or an empty list |
| `formattedStar` | For example `[★20]` |

- Calls are thread-safe and do not block. They also work for offline players who have joined this world.
- The result is an immutable snapshot, not a live object. Query again when you need fresh values.
- The result is empty when Better Leveling is not running or does not know the player.
  `BetterLevelingAPI.isAvailable()` distinguishes the first case.
- If the dependency is optional, check `ModList.get().isLoaded("betterleveling")` (NeoForge) or
  `FabricLoader.getInstance().isModLoaded("betterleveling")` (Fabric) before loading the class that uses the API.
- Only `com.betterleveling.api` is public; `api.internal` and all other packages may change. The 1.0.0 API has no
  events or write methods.

## Building from source

Requires Java 21. [Stonecutter](https://stonecutter.kikugie.dev/) builds every loader and Minecraft version from one
source tree. Each target is a Gradle project named `<minecraft-version>-<loader>`:

```sh
./gradlew :1.21.1-neoforge:build
./gradlew :1.21.11-fabric:build
```

The jar is written to `versions/<minecraft-version>-<loader>/build/libs/` as
`betterleveling-<loader>-<minecraft-version>-<mod-version>.jar`. `build` includes the tests.

SimpleEconomy needs no setup. The build compiles against its API from, in order: the jar given with
`-Psimpleeconomy_jar=<path>`, a `1.21.1-neoforge` build in `../SimpleEconomy`, or the API source snapshot in
`gradle/api/`. SimpleEconomy is never packaged into the Better Leveling jar.

The build results can be checked with a script (Python 3.11 or newer). It verifies that each target ran at least 262
tests without failures, the nested SQLite jar, the loader metadata, the single optional home mixin, and that neither
SLF4J nor SimpleEconomy is shipped. Name the targets you built, or none to check all 24:

```sh
python3 scripts/verify_jars.py 1.21.1-neoforge 1.21.11-fabric
```

CI builds, tests and verifies all 24 targets on every push and pull request.

## License

MIT
