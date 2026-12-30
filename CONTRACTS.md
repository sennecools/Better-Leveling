# Better Leveling 1.0.0 integration contracts

Binding for every lane. Mod id `betterleveling`, Java 21, Minecraft 1.21.1, NeoForge 21.1.x, server-side only
(vanilla clients join without the mod). Signatures written here and in `api/**`, `core/**`, `bridge/**` are exact:
add private helpers freely, but change a public signature, table, column, key or ordering only through the contracts
owner. Section numbers are referenced from code.

## 0. Ground rules

- **Loader boundary.** `net.minecraft.*`, `net.neoforged.*`, `com.mojang.*` and `org.spongepowered.*` imports are
  allowed only in `bridge`, `runtime`, `presentation`, `ui`, `command`, `integration.quests`, `integration.perks`,
  `integration.cobblemon` and `mixin`. Every other package (`api`, `core`, `config`, `storage`, `progression`,
  `daily`, `cosmetics`, `service`, `integration.economy`) is plain Java 21 plus `java.sql` with the embedded
  `org.xerial:sqlite-jdbc` driver (storage only, loaded by `storage.SqliteDriver`), `com.google.gson` (config only), `org.slf4j` (logging) and `com.simpleeconomy.api` (integration.economy
  only), and is unit-tested without Minecraft.
- **Optional mods are never linked.** FTB Quests, FTB Chunks, FTB Essentials and Cobblemon are reached only by
  reflection inside their `integration.*` package (or by string-targeted mixin, §10). SimpleEconomy is
  `compileOnly`; its classes are touched only inside `integration.economy`, which runtime constructs only after
  `ModList.get().isLoaded("simpleeconomy")` (§13.3). No other class may import or reflect on optional-mod types.
- **Ids.** Players are `java.util.UUID`, stored as lowercase canonical 36-char `TEXT`. Game content ids are
  lowercase namespaced strings (`ResourceLocation.toString()`, built only by `bridge.GameIds`). Cosmetic and
  template ids match `core.Checks.ID` (`[a-z0-9_.-]{1,48}`). FTB quest ids are the quest's hex code string.
- **Time.** `java.time.Clock` is injected (`Clock.systemUTC()` in production, `TestClocks.fixed()` in tests). Stored
  timestamps are `INTEGER` epoch millis UTC taken from `Tx.now()`. The **game day** is
  `LocalDate.now(clock.withZone(config.daily().zone()))`, stored as ISO `yyyy-MM-dd` `TEXT`; it is used by both the
  XP ledger and dailies.
- **Money** is SimpleEconomy `long` minor units. No `float`/`double` where XP or money flows; percentages are `int`.
- **Threads.** One DB thread (§5). "Main thread" is an injected `Executor`: `server.execute` while running, inline
  after `ServerStoppingEvent` (§13.2); `Runnable::run` in tests. All game-facing mutation, port calls, feedback and
  future callbacks happen on the main thread. Never `join()`/`get()` a future on the main thread except via
  `Storage.transactionBlocking` during start/stop.
- **Mutable state** lives in the database and changes only inside a `Storage` transaction. Services expose
  committed immutable snapshots behind one `volatile` field, replaced only from `Tx.afterCommit` hooks. Transient
  main-thread state (AFK timers, placed-block positions, ActionBar aggregation, BossBars, menus, event buffers) is
  allowed but never authoritative and never persisted.
- **Expected failures are values** (`ActionResult`, `CoinResult`, `PerkReport.Status`). Futures complete
  exceptionally only for programming errors or `StorageException` from `Storage` itself.
- Comments: at most one line; none by default.

## 1. Packages and owners

| Package / file | Lane | MC |
|---|---|---|
| `api/**`, `core/**`, `bridge/**`, their tests (incl. `core/testkit`), `CONTRACTS.md` | contracts | bridge only |
| `config/**` | xp | no |
| `progression/**` | xp | no |
| `storage/**` | storage | no |
| `daily/**` | daily | no |
| `cosmetics/**` | cosmetics | no |
| `presentation/**` | cosmetics | yes |
| `service/**`, `integration/economy/**` | service | no |
| `integration/quests/**` | ftb | yes (reflection) |
| `integration/perks/**`, `mixin/**`, `resources/betterleveling.mixins.json` | perks | yes |
| `integration/cobblemon/**` | cobble | yes (reflection) |
| `runtime/**` | runtime | yes |
| `ui/**`, `command/**` | ui | yes |
| Gradle, `META-INF/neoforge.mods.toml`, `pack.mcmeta`, `LICENSE` | build | — |

Lanes depend only on `api`/`core`/`bridge` types, never on another lane's classes. The single exception is
`runtime`, which constructs the concrete classes named in §13.1.

## 2. Public API — `com.betterleveling.api` (frozen)

```java
public final class BetterLevelingAPI {
    public static Optional<PlayerProgressionView> getProgressionView(UUID player); // NPE on null; empty when not running or unknown
    public static boolean isAvailable();
}
public record PlayerProgressionView(UUID uuid, int level, long xp, long xpForNextLevel, int star, String starIcon,
        Optional<String> title, Optional<String> badge, List<Integer> nameGradientRgb, String formattedStar,
        List<Integer> namePlateRgb)
public interface api.internal.ProgressionViewSource { Optional<PlayerProgressionView> view(UUID player); }
public final class api.internal.ApiInstaller { install(source) /* ISE if one installed */; boolean uninstall(source); ProgressionViewSource current(); }
```
- Thread-safe, non-blocking, any thread: reads the service's committed cache (§12.2), which holds **every player
  that ever joined this world** (loaded at start), online or not.
- Field semantics: `xp` is XP into the current level; `xpForNextLevel` is 0 at max level; `star`/`starIcon` per §6;
  `title`/`badge` are the plain `text` of the equipped TITLE/BADGE cosmetic; `nameGradientRgb` the `colors` of the
  equipped NAME_GRADIENT (empty = none); `formattedStar` = `"[" + starIcon + level + "]"`, e.g. `[★12]`.
- `namePlateRgb` holds the equipped plate's fill and border colours, in that order. It is empty when there
  is no plate. The previous ten-argument constructor remains available and supplies an empty list.
- Built only by `core.progression.ProgressionViews.build`. Equipped ids missing from the catalog read as unequipped.

## 3. Core type index (all in `core`, pure, immutable records validate in constructors)

| Package | Types |
|---|---|
| `core` | `Checks` |
| `core.config` | `BetterLevelingConfig`, `ProgressionConfig`, `StarTier`, `LevelMilestone`, `XpConfig`, `ActiveTimeXp`, `QuestXp`, `DiminishingBand`, `MiningXp`, `CombatXp`, `CobblemonXp`, `DailyConfig`, `ChallengeTemplate`, `CosmeticsConfig`, `PresentationConfig`, `IntegrationsConfig`, `StorageSettings` |
| `core.event` | `GameplayEvent` (sealed: `PlayerJoined`, `PlayerLeft`, `ActivePlaytime`, `ItemCrafted`, `ItemObtained`, `BlockMined`, `MobKilled`, `QuestCompleted`, `PokemonCaught`, `PokemonBattleWon`, `PokemonEvolved`, `EggHatched`, `PokedexEntryAdded`), `BattleKind`, `GameplayEventSink` |
| `core.progression` | `XpSource`, `XpClaim`, `XpDecision`, `SourceTotal`, `DailyXpTotals`, `LevelProgress`, `ProgressionRecord`, `ProgressionRules`, `ProgressionViews` |
| `core.daily` | `ChallengeType`, `QuestRef`, `QuestFrontierProvider`, `DailyContext`, `DailyAssignment`, `DailyDay`, `DailyProgress`, `DailyPlanner` |
| `core.cosmetic` | `CosmeticCategory`, `CosmeticToggle`, `CosmeticSource`, `CosmeticDefinition`, `OwnedCosmetic`, `Loadout`, `CosmeticCatalog`, `PurchaseEligibility` |
| `core.economy` | `CoinGateway`, `CoinResult`, `CoinDirection`, `CoinPurpose`, `CoinTxStatus`, `CoinTransaction`, `CoinKeys` |
| `core.perk` | `PerkTargets`, `ChunkExtras`, `ChunkPerkPort`, `PerkGrantRecord`, `PerkReport`, `PerkReconciler` |
| `core.feedback` | `Feedback` (sealed: `XpGained`, `CoinsGained`, `ChallengeCompleted`, `LevelUp`, `CosmeticUnlocked`, `DailyUpdated`, `PlayerStateChanged`), `FeedbackSink`, `ChallengeTracker` |
| `core.storage` | `Storage`, `Tx`, `TxWork`, `StorageState`, `StorageException`, `ProgressionRepository`, `XpLedgerRepository`, `QuestPayoutRepository`, `DailyRepository`, `CosmeticRepository`, `PerkGrantRepository`, `CoinTransactionRepository` |
| `core.service` | `LevelingService`, `PlayerSnapshot`, `ActionResult`, `RuleSet`, `ServicePorts`, `IntegrationStatus`, `ReloadOutcome` |

Enums whose names are persisted (`XpSource`, `ChallengeType`, `CosmeticCategory`, `CosmeticToggle`,
`CosmeticSource`, `CoinPurpose`, `CoinTxStatus`, `BattleKind`) are append-only.

## 4. Configuration — `com.betterleveling.config` (xp lane)

File: `<server dir>/config/betterleveling/config.json` (`server.getServerDirectory().resolve(...)`). The record tree
rooted at `core.config.BetterLevelingConfig` **is** the JSON schema: field names = record component names, enums
by name, maps as JSON objects (`XpSource` keys by name), colors as decimal `int` RGB. `BetterLevelingConfig.defaults()`
is the default content; `configVersion` must be `1`.

```java
public final class ConfigService {
    public static ConfigService load(Path file) throws ConfigException; // creates dirs; writes defaults when missing
    public Path file();
    public BetterLevelingConfig current();                               // never null
    public BetterLevelingConfig reload() throws ConfigException;         // on failure current() is unchanged
}
public final class ConfigException extends Exception                    // message names the JSON path and problem
public final class ConfigCodec {
    public static String toJson(BetterLevelingConfig config);            // pretty, UTF-8, stable field order
    public static BetterLevelingConfig fromJson(String json) throws ConfigException;
}
```
- `fromJson` parses to a `JsonElement`, **deep-merges it onto `toJsonTree(defaults())`** (objects merge per key;
  arrays and scalars replace), then deserializes with Gson record support so every record constructor validates.
  `daily.tierRewards` is never merged with the defaults: only the tiers in the file apply, each with both `xp` and
  `coins`. A file without that key also gets the reward defaults from before 1.2.0 for whatever it leaves out:
  `globalDailyCap` 400, `dailyChallengeXp` 35, `dailyBonusXp` 60, caps DAILY_CHALLENGE 105 and DAILY_BONUS 60,
  `challengeCoins` 0 and `bonusCoins` 0.
  Unknown keys are ignored with a WARN. Any `IllegalArgumentException`/`JsonParseException` becomes `ConfigException`.
- `load` writes the merged result back only when the file was missing (never rewrites a user file).
- Only runtime calls `ConfigService`; everything else receives `BetterLevelingConfig` or a `RuleSet`.
- Changes to `integrations` and `storage` take effect at next server start; everything else on reload.

## 5. Storage — `com.betterleveling.storage` (storage lane)

### 5.1 API
```java
public final class SqliteStorage implements core.storage.Storage {
    public static SqliteStorage open(Path databaseFile, StorageSettings settings, Executor callbackExecutor, Clock clock);
        // throws StorageException(FAILED) on open/migration failure; creates parent dirs
}
```
Internal classes (`DbExecutor`, `Migrations`, `Sqlite*Repository`) are free. `core.storage` semantics (Javadoc
there) are binding; summary:
- One daemon thread `BetterLeveling-DB`, one connection, `ArrayBlockingQueue(settings.queueCapacity())`. Each
  transaction: `BEGIN IMMEDIATE` → `work.run(tx)` → `COMMIT` (or `ROLLBACK` when `setRollbackOnly()` was called or
  work threw) → `afterCommit` hooks in order on the DB thread → future completed via `callbackExecutor`.
- `transactionBlocking` waits on the calling thread and returns the value directly (no `callbackExecutor`); it throws
  the same exceptions the future would carry. Calling it on the DB thread → `IllegalStateException`.
- Pragmas: `journal_mode=WAL`, `synchronous=FULL`, `foreign_keys=ON`, `busy_timeout=settings.busyTimeoutMillis()`.
- Failures: queue full → `StorageException(BUSY)` without running; state ≠ `OPEN` → `UNAVAILABLE`; SQLite
  `CONSTRAINT*` → `CONSTRAINT` (rollback, state unchanged); `IOERR*`, `FULL`, `CORRUPT`, `NOTADB`, `CANTOPEN`,
  `READONLY` → `FAILED` and state `FAILED` (all later work `UNAVAILABLE`); other `SQLException` → `FAILED`, state
  unchanged. A `RuntimeException` from work rolls back and is delivered unchanged; state unchanged. An `afterCommit`
  hook throwing → logged ERROR, state `FAILED`, the future still completes with the committed value.
- Operations slower than `slowOperationWarnMillis` (enqueue → completion) log WARN with the operation name.
- `shutdown(timeout)`: state `CLOSING` (new work `UNAVAILABLE`), drain the queue, `PRAGMA wal_checkpoint(TRUNCATE)`,
  close, state `CLOSED`; returns false on timeout and fails abandoned futures with `UNAVAILABLE`. `close()` =
  `shutdown(settings.shutdownTimeout())`. Idempotent.
- Migrations: `schema_migrations(version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_at INTEGER NOT NULL)`; each
  migration in its own transaction. If the file already has applied versions and pending ones exist, first
  `VACUUM INTO '<file>.v<current>-<yyyyMMddHHmmss>.bak'`, keeping the 3 newest backups. A DB version newer than the
  code → `StorageException(FAILED)` (no downgrade).

### 5.2 Schema V1 (`version 1`, name `initial`)
```sql
CREATE TABLE player_progression (
  player_uuid TEXT PRIMARY KEY,
  last_known_name TEXT NOT NULL,
  level INTEGER NOT NULL CHECK (level >= 1),
  xp INTEGER NOT NULL CHECK (xp >= 0),
  total_xp INTEGER NOT NULL CHECK (total_xp >= 0),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL);
CREATE INDEX idx_progression_name ON player_progression(last_known_name COLLATE NOCASE);
CREATE TABLE xp_daily_ledger (
  player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  day TEXT NOT NULL,
  source TEXT NOT NULL,
  xp INTEGER NOT NULL CHECK (xp >= 0),
  events INTEGER NOT NULL CHECK (events >= 0),
  PRIMARY KEY (player_uuid, day, source));
CREATE INDEX idx_ledger_day ON xp_daily_ledger(day);
CREATE TABLE quest_payouts (
  player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  quest_id TEXT NOT NULL,
  tier INTEGER NOT NULL,
  xp INTEGER NOT NULL CHECK (xp >= 0),
  day TEXT NOT NULL,
  paid_at INTEGER NOT NULL,
  PRIMARY KEY (player_uuid, quest_id));
CREATE TABLE daily_days (
  player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  day TEXT NOT NULL,
  rerolls_used INTEGER NOT NULL CHECK (rerolls_used >= 0),
  PRIMARY KEY (player_uuid, day));
CREATE TABLE daily_assignments (
  player_uuid TEXT NOT NULL,
  day TEXT NOT NULL,
  slot INTEGER NOT NULL CHECK (slot >= 0),
  template_id TEXT NOT NULL,
  type TEXT NOT NULL,
  target TEXT NOT NULL,
  description TEXT NOT NULL,
  required INTEGER NOT NULL CHECK (required > 0),
  progress INTEGER NOT NULL CHECK (progress >= 0),
  bonus INTEGER NOT NULL CHECK (bonus IN (0, 1)),
  xp_reward INTEGER NOT NULL CHECK (xp_reward >= 0),
  coin_reward INTEGER NOT NULL CHECK (coin_reward >= 0),
  paid INTEGER NOT NULL CHECK (paid IN (0, 1)),
  PRIMARY KEY (player_uuid, day, slot),
  FOREIGN KEY (player_uuid, day) REFERENCES daily_days(player_uuid, day) ON DELETE CASCADE);
CREATE TABLE cosmetics_owned (
  player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  cosmetic_id TEXT NOT NULL,
  source TEXT NOT NULL,
  acquired_at INTEGER NOT NULL,
  PRIMARY KEY (player_uuid, cosmetic_id));
CREATE TABLE cosmetics_loadout (
  player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  category TEXT NOT NULL,
  cosmetic_id TEXT NOT NULL,
  PRIMARY KEY (player_uuid, category));
CREATE TABLE cosmetic_toggles (
  player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  toggle TEXT NOT NULL,
  PRIMARY KEY (player_uuid, toggle));
CREATE TABLE perk_grants (
  player_uuid TEXT PRIMARY KEY REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  admin_claim_chunks INTEGER NOT NULL CHECK (admin_claim_chunks >= 0),
  admin_force_load_chunks INTEGER NOT NULL CHECK (admin_force_load_chunks >= 0),
  level_claim_chunks INTEGER NOT NULL CHECK (level_claim_chunks >= 0),
  level_force_load_chunks INTEGER NOT NULL CHECK (level_force_load_chunks >= 0),
  level_homes INTEGER NOT NULL CHECK (level_homes >= 0),
  written_claim_chunks INTEGER NOT NULL CHECK (written_claim_chunks >= 0),
  written_force_load_chunks INTEGER NOT NULL CHECK (written_force_load_chunks >= 0),
  prewrite_claim_chunks INTEGER CHECK (prewrite_claim_chunks >= 0),
  prewrite_force_load_chunks INTEGER CHECK (prewrite_force_load_chunks >= 0),
  updated_at INTEGER NOT NULL,
  CHECK ((prewrite_claim_chunks IS NULL) = (prewrite_force_load_chunks IS NULL)));
CREATE TABLE coin_transactions (
  idempotency_key TEXT PRIMARY KEY,
  player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
  purpose TEXT NOT NULL,
  target TEXT NOT NULL,
  amount INTEGER NOT NULL CHECK (amount > 0),
  status TEXT NOT NULL,
  attempts INTEGER NOT NULL CHECK (attempts >= 0),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL);
CREATE INDEX idx_coin_pending ON coin_transactions(status, created_at);
CREATE INDEX idx_coin_player ON coin_transactions(player_uuid, purpose, created_at);
```
Mapping: record components map 1:1 to the columns named alike; booleans are `0/1`; enums by `name()`; dates ISO.
`DailyDay.bonusPurchased` is derived from its assignments (not stored). `daily_assignments` stores the target and
rewards as assigned; the tier is not stored but looked up with `DailyConfig.tierFor(template_id)`, so tiers need no
migration. `XpLedgerRepository.loginStreak` counts
consecutive game days ending today or yesterday with at least one `LOGIN` ledger event (including 0-XP claims).
`cosmetic_toggles` holds only **disabled**
toggles; `saveLoadout` deletes and reinserts that player's `cosmetics_loadout` and `cosmetic_toggles` rows.
`DailyRepository.save` upserts `daily_days` and replaces all assignments of that day. `CoinTransactionRepository.update`
writes only `status`, `attempts`, `updated_at`. Orderings are those stated in the repository Javadoc.

### 5.3 Tests
`storage.SqliteStorageContractTest extends core.testkit.StorageContractTest` (file in `@TempDir`, callbacks
`Runnable::run`) and must pass unchanged. Additional storage tests: reopen persists data and does not re-run
migrations; pragmas are WAL/FULL/FK on; queue-full → `BUSY`; shutdown barrier drains queued work; rollback on
`RuntimeException`; backup created on upgrade path (simulate with a fake V2 in test).

## 6. Progression rules — `com.betterleveling.progression` (xp lane)

```java
public final class ConfiguredProgressionRules implements core.progression.ProgressionRules {
    public ConfiguredProgressionRules(BetterLevelingConfig config);
}
```
- Levels are `1..maxLevel` (default 100); new players are level 1, xp 0.
- `xpForNextLevel(L) = curveBase + curveLinear·L + floor(curveQuadraticPermille·L²/1000)` for `1 ≤ L < maxLevel`,
  else 0. Defaults give `100 + 12L + floor(0.35L²)`. Use `Math.*Exact`.
- `star(L) = min(L / levelsPerStar, starTiers.size() - 1)` (default 0..10, 11 tiers); `formattedStar` per §2.
  `starTiers` holds 1 to `maxLevel / levelsPerStar + 1` entries; higher levels keep the last one.
- `claimFor(event)` (empty when the amount is 0 or the event has no XP):

| Event | Source | Amount |
|---|---|---|
| `PlayerJoined` | LOGIN | `xp.loginXp` (once/day is enforced by the LOGIN cap = loginXp) |
| `ActivePlaytime(m)` | ACTIVE_TIME | `activeTime.xpPerInterval · (m / activeTime.intervalMinutes)` |
| `BlockMined(id)` | MINING | `mining.blocks[id]` |
| `MobKilled(id, hostile)` | COMBAT | `combat.entities[id]` if present, else `hostile ? hostileDefaultXp : 0` |
| `QuestCompleted(tier)` | QUEST | `quests.tierXp[clamp(tier, 1, size) - 1]` |
| `PokemonCaught(shiny)` | COBBLEMON | `shiny ? shinyCatchXp : catchXp` |
| `PokemonBattleWon(WILD/NPC)` | COBBLEMON | `wildBattleXp` / `npcBattleXp` |
| `PokemonEvolved` / `EggHatched` / `PokedexEntryAdded` | COBBLEMON | `evolveXp` / `hatchXp` / `newSpeciesXp` |
| others | — | empty |

  DAILY_CHALLENGE, DAILY_BONUS and ADMIN claims are built by the service from `DailyAssignment.xpReward()` /
  the admin amount.
- `decide(claim, level, today)`, `today` excluding this claim, in this order:
  1. `level >= maxLevel` → granted 0, `MAX_LEVEL`.
  2. ADMIN → full amount, `NONE`.
  3. QUEST: `n = today.get(QUEST).events()`; walk `quests.diminishing` bands cumulatively (default first 10 → 100%,
     next 10 → 50%, next 10 → 20%); beyond all bands → 0%. `amount = floor(amount·pct/100)`; if reduced → `DIMINISHED`.
  4. `amount = min(amount, max(0, xp.dailyCap(source) - today.get(source).xp()))`; if reduced → `SOURCE_CAP`.
  5. Only for sources with `XpSource.globalCapped()`: `amount = min(amount, max(0, xp.globalDailyCap -
     today.cappedTotal()))`; if reduced → `GLOBAL_CAP`. `DAILY_CHALLENGE` and `DAILY_BONUS` are exempt from the
     global cap and do not count toward `cappedTotal()`, so completed dailies always pay their source-capped reward.
  `limit` is the last step that reduced the amount (`NONE` iff granted == claim).
- `addXp(level, xp, granted)`: add, then while `level < maxLevel && xp >= xpForNextLevel(level)` subtract and level
  up; at `maxLevel` xp becomes 0 (surplus discarded).
- `perkTargets(L)` = sum of `claimChunks/forceLoadChunks/homes` of milestones with `level ≤ L`;
  `milestonesBetween(a, b)` = milestones with `a < level ≤ b`, ascending.
- Tests: curve values (L=1 → 112, L=10 → 255, L=99 → 4718), stars, every cap step, diminishing band edges
  (quest #10, #11, #21, #31), global cap across sources, ADMIN bypass, multi-level-up, max-level clamp.

## 7. Cosmetics — `com.betterleveling.cosmetics` (pure) and `presentation` (MC) (cosmetics lane)

```java
public final class ConfiguredCosmeticCatalog implements core.cosmetic.CosmeticCatalog {
    public ConfiguredCosmeticCatalog(CosmeticsConfig config);
}
```
`CosmeticDefinition` field use per category (enforced by its constructor):

| Category | `text` | `colors` | `resourceId` |
|---|---|---|---|
| TITLE | title text | ≥1 (gradient if >1) | "" |
| BADGE | glyph, ≤4 code points | ≥1 (first used) | "" |
| NAME_GRADIENT | "" | ≥1 stops | "" |
| TRAIL | "" | any (ignored) | particle id (`SimpleParticleType` only) |
| JOIN/LEAVE/DEATH_MESSAGE | template containing `{player}` | optional first = color | "" |
| LEVEL_UP_EFFECT | "" | firework colors (empty = no fireworks) | sound event id |
| CHAT_COLOR | "" | 1 or 2 (blend over the message) | "" |
| NAME_PLATE | "" | exactly 2: fill, border | "" |

Ownership is always a `cosmetics_owned` row: `MILESTONE` (granted by reaching a milestone listing it), `PURCHASE`
(price > 0, level ≥ `requiredLevel`) or `ADMIN`. `price == 0` means not for sale. `purchaseEligibility` checks in
order UNKNOWN, ALREADY_OWNED, NOT_FOR_SALE, LEVEL_TOO_LOW, OK; `canEquip` = exists ∧ category matches ∧ owned.
A CHAT_COLOR or NAME_PLATE entry with `price == 0` is unlocked by level, unless the `cosmeticIds` of any milestone names
it (then only that milestone grants it). It gets a `MILESTONE` row at join and on level-up once level ≥ `requiredLevel`,
also for players who passed that level before the entry existed. That catch-up (at join, or `requiredLevel` ≤ the old
level) is silent, without `CosmeticUnlocked`. A milestone already passed is not granted again; an operator uses
`/leveladmin grantcosmetic`.

Default catalog (`CosmeticsConfig.defaults()`): every entry is for sale, a default milestone reward or unlocked by level,
never two of these.
Released default ids are never removed, because players own them by id. A config file that has its own `catalog` or
`milestones` list keeps it, so new defaults reach existing servers only when the owner edits the file.

Presentation (`presentation.Presentation`, §11) renders: name tags/tab list, join/leave/death lines, level-up
title/sound/fireworks, trails, ActionBar XP/coins aggregation and the challenge BossBar. The chat color is applied to the
message by the server; text that already has a color keeps it. A name plate is announced to Better-UI (NeoForge) by an
empty sibling in the display name with insertion `betterleveling:plate:<fill hex>:<border hex>:<profile name>`.

## 8. Dailies — `com.betterleveling.daily` (daily lane)

```java
public final class ConfiguredDailyPlanner implements core.daily.DailyPlanner {
    public ConfiguredDailyPlanner(BetterLevelingConfig config);     // every id and #tag resolves to itself, no warnings
    public ConfiguredDailyPlanner(BetterLevelingConfig config, TargetLookup targets, Consumer<String> warn);
}
@FunctionalInterface
public interface TargetLookup {
    Set<String> resolve(ChallengeType type, String token);          // registry ids; empty = unknown; any thread
}
```
- `ChallengeTemplate(..., String tier, Integer minLevel, Integer maxLevel)`: omitted or null values become `"medium"`,
  `1` and `Integer.MAX_VALUE`. `tier` is exactly `medium`, `hard` or `expert`; `eligibleAt(level)` is inclusive on both
  ends. The constructors without these components, and `DailyConfig` without `tierRewards`, remain.
- **Targets**: CRAFT_ITEM, OBTAIN_ITEM, MINE_BLOCK and KILL_MOB take `*` or a comma list of namespaced ids and `#tags`;
  spaces around entries are stripped and `*` cannot be part of a list. CATCH_POKEMON takes `*` or one species id. The
  planner constructor drops tokens that `TargetLookup` resolves to nothing, warns once per type and token, and drops
  templates left without a target.
- Candidates: every remaining template with `context.supports(type)` (generic always, Cobblemon types only with
  Cobblemon) and `eligibleAt(context.level())`. Quests are never regular. Config guarantees ≥ picks + 1 generic
  templates, but level bands and unknown targets can leave fewer candidates.
- `generate`: slots `0..picks-1` ask for the tiers medium, hard, expert in turn. Each is a weighted draw without
  replacement from the candidates of that tier, or from all remaining candidates when the tier is empty. When no
  candidates remain the day has fewer regular slots. Then the **bonus choices** (`bonus = true`) from slot
  `picksPerDay` on: up to `ConfiguredDailyPlanner.MAX_QUEST_BONUS_CHOICES` (3) distinct frontier quests drawn uniformly
  without replacement, when `questChallengeWeight > 0` and `context.supports(COMPLETE_QUEST)`; otherwise one generic
  bonus (weighted, any tier, a generic candidate not used by the day), or none when there is no such candidate.
  `bonusPurchased` is true iff a bonus is present (nothing is bought). A quest becomes `templateId "quest"`,
  `COMPLETE_QUEST`, `target = questId`, `description = "Complete quest: " + title`, `required 1`.
- Rewards: regular `daily.tierRewards[tier]`, or `xp.dailyChallengeXp` and `daily.challengeCoins` when the tier is
  absent; bonus `xp.dailyBonusXp` and `daily.bonusCoins`, whatever its tier. Defaults (XP / minor units): medium
  50 / 7 500, hard 90 / 15 000, expert 160 / 30 000, bonus 100 / 15 000. Source caps are 300 (DAILY_CHALLENGE) and 100
  (DAILY_BONUS), both outside the global cap of 650 (§6).
- **Tier lookup**: `DailyConfig.tierFor(templateId)` reads the current config; ids without a template are `medium`.
  Assignments keep the target and rewards they were created with; config changes apply to the next generated day, a
  reroll or `/leveladmin resetdailies` (§12.5).
- **Bonus claim**: the day's bonus is claimed once any bonus assignment is completed. Only the first completed bonus
  pays; afterwards no other bonus assignment ever progresses or completes.
- `tryReroll(day, slot, context, random)`: any incomplete slot; missing, completed, or a bonus slot after the bonus is
  claimed → `IllegalArgumentException`. Regular slot: weighted draw of a candidate of the same tier not present in
  `day`. Bonus slot (keeps `bonus = true`): a uniformly drawn frontier quest not shown in `day`, else a generic
  candidate not present in `day`, of the same tier unless the current bonus is a quest. No replacement → empty; the
  caller then charges and counts nothing. `reroll` is the same but throws `IllegalStateException` instead of returning
  empty. The interface default of `tryReroll` wraps `reroll`.
- The daily reroll limit is `freeRerollsPerDay + rerollsPerDay`: the first `freeRerollsPerDay` rerolls are free, and
  `rerollsPerDay` counts the paid rerolls after them (defaults 1 free + 1 paid at `rerollPrice` 5 000 minor units).
- `bonus(day)`: one extra bonus choice, a quest or a generic candidate of any tier, at slot
  `max(picksPerDay, highest slot + 1)`; the service no longer calls it.
- `apply(day, event)`: for each incomplete assignment whose type is in `DailyPlanner.matchableBy(event)`, where an id
  matches a target when any of its tokens resolves to that id:
  CRAFT_ITEM/OBTAIN_ITEM `+count` if target is `*` or matches itemId; MINE_BLOCK `+1` if `*` or it matches blockId;
  KILL_MOB `+1` if target matches entityTypeId, or target `*` and `hostile`; ACTIVE_TIME `+minutes`;
  CATCH_POKEMON `+1` if `*` or speciesId; CATCH_TYPE `+1` if `types` contains target; DEFEAT_WILD/DEFEAT_NPC,
  EVOLVE_POKEMON, HATCH_EGG `+1`; COMPLETE_QUEST `+1` if target equals questId. Progress clamps at `required`.
  Bonus assignments are skipped once the bonus is claimed, including later ones in the same call.
  `newlyCompleted` = assignments that became complete in this call (unpaid). No match → equal day, empty list.
- Randomness only from the passed `RandomGenerator`; the service passes `new SplittableRandom(DailyPlanner.seed(...))`
  with the salts documented on `seed`, so results are deterministic per player/day.
- Tests: deterministic generation, generic-only without integrations, cobblemon inclusion, up to 3 distinct quest
  bonus choices and the generic bonus fallback, tier order, level bands and shortage, same-tier reroll exclusion and
  the empty result for regular and bonus slots, id lists, tags and unknown targets, every matching rule, clamp,
  newlyCompleted only once, only the first of several completed bonuses pays.

## 9. Economy — `com.betterleveling.integration.economy` (service lane) and the coin journal

```java
public final class SimpleEconomyCoinGateway implements core.economy.CoinGateway {
    public SimpleEconomyCoinGateway();          // constructed only when ModList has "simpleeconomy" (§13.3)
}
```
- Resolves `SimpleEconomyAPI.getIfAvailable()` on **every call** (SimpleEconomy may start after us); absent →
  `UNAVAILABLE`. Calls `deposit/withdraw(player, amount, reason, key)`; SimpleEconomy completes on the main thread.
- Mapping: `SUCCESS` (incl. replayed) → SUCCESS; `INSUFFICIENT_FUNDS`, `ACCOUNT_NOT_FOUND` → INSUFFICIENT_FUNDS;
  `INVALID_AMOUNT`, `INVALID_REQUEST`, `LIMIT_EXCEEDED`, `IDEMPOTENCY_CONFLICT` → REJECTED; `BUSY` → BUSY;
  `UNAVAILABLE` → UNAVAILABLE; `FAILED` or exceptional completion → FAILED (logged). `format` delegates, else
  `Long.toString`.
- Reasons: `"Better Leveling: level <n> milestone"`, `"Better Leveling: daily challenge"`, `"Better Leveling:
  cosmetic <id>"`, `"Better Leveling: daily reroll"`, `"Better Leveling: bonus challenge"`, `"Better Leveling: refund"`.

**Key registry** (built only by `CoinKeys`; SimpleEconomy stores them as `api:<key>`):

| Purpose | Key | `target` |
|---|---|---|
| MILESTONE_REWARD | `betterleveling:milestone:<player>:<level>` | `<level>` |
| CHALLENGE_REWARD | `betterleveling:challenge:<player>:<day>:<slot>` | `<day>:<slot>` |
| COSMETIC_PURCHASE | `betterleveling:purchase:<requestId>` | `<cosmeticId>` |
| REROLL_PURCHASE | `betterleveling:purchase:<requestId>` | `<day>:<slot>` |
| BONUS_PURCHASE | `betterleveling:purchase:<requestId>` | `<day>` |
| REFUND | `<original key>:refund` | `<original key>` |

**Journal state machine** (`coin_transactions`, service lane):
- *Standalone* (`integrations.simpleEconomy == false`): no rows are ever written; coin rewards are skipped; rerolls
  and the bonus challenge are **free**; cosmetic purchase → `ECONOMY_UNAVAILABLE`.
- *Deposits* (MILESTONE_REWARD, CHALLENGE_REWARD, REFUND): inserted `PENDING` with `insertIfAbsent` in the **same
  transaction** as their cause (amount > 0 only). After commit, on the main thread: `coins.deposit(key)`; SUCCESS →
  tx `COMPLETED` then `Feedback.CoinsGained`; REJECTED/INSUFFICIENT_FUNDS → `FAILED` (ERROR log); BUSY/UNAVAILABLE/
  FAILED → stays `PENDING` with `attempts + 1`. Pending deposits are retried at `start()`, on the player's join and
  every 6000 ticks. Because keys are deterministic, re-reaching a level never pays twice.
- *Withdraws* (purchases), main thread:
  1. Validate against the cache; tx A: re-validate, reject with `IN_PROGRESS` if a `PENDING` row of the same player
     and purpose exists for the same target, then insert `PENDING` with key `CoinKeys.purchase(UUID.randomUUID())`.
  2. `coins.withdraw(key)`.
  3. SUCCESS → tx B: re-check the effect still applies; apply it and mark `COMPLETED`; if it no longer applies
     (e.g. stale day, already owned) mark `REFUNDED` and insert a `REFUND` deposit (then deposit flow). Non-SUCCESS →
     tx `FAILED`; result INSUFFICIENT_FUNDS → `INSUFFICIENT_FUNDS`, UNAVAILABLE → `ECONOMY_UNAVAILABLE`, BUSY →
     `BUSY`, else `FAILED`.
  4. Recovery: a `PENDING` withdraw found at `start()` re-issues `withdraw` with the **same key** (SimpleEconomy
     replays instead of charging twice) and continues at step 3.

## 10. Perks — `com.betterleveling.integration.perks` and `mixin` (perks lane)

```java
public final class FtbChunksPerkPort implements core.perk.ChunkPerkPort {
    public static Optional<FtbChunksPerkPort> create(MinecraftServer server); // empty + WARN when reflection fails
}
public final class HomeLimitHook {
    public static void install(ToIntFunction<UUID> bonusHomes);  // runtime, at start
    public static void clear();                                  // runtime, at stop
    public static int bonus(UUID player);                        // 0 when not installed; never throws
    public static boolean mixinApplied();                        // set by the mixin plugin in postApply
}
```
- FTB Chunks: personal (player) team data via reflection. `read` returns the absolute `extraClaimChunks` /
  `extraForceLoadChunks`; `write` sets both absolutely, `markDirty()`, `updateLimits()` and sends
  `SendGeneralDataPacket` to the team's online members. Main thread only.
- **Preserve extras** is defined only by `core.perk.PerkReconciler` (tested in core):
  first contact adopts existing values as admin extras; afterwards `actual - written` drift is attributed to admin
  extras (clamped ≥ 0); target written = admin extras + `rules.perkTargets(level)`.
  While a write is unconfirmed, an exact match to the saved pre-write pair triggers a retry without changing
  admin extras. An admin restoring that exact pair before confirmation is indistinguishable from a lost write.
  Reading back the expected values clears the saved pair on the next sync.
- FTB Essentials homes: `betterleveling.mixins.json` (`"required": false`, plugin
  `com.betterleveling.mixin.BetterLevelingMixinPlugin implements IMixinConfigPlugin`). The plugin applies the mixin
  only when FTB Essentials is loaded and `dev/ftb/mods/ftbessentials/util/SavedTeleportManager$HomeManager.class`
  exists as a resource (no version allowlist), and checks the target method by name and descriptor
  (`getMaxSize(Lnet/minecraft/server/level/ServerPlayer;)I`). The mixin (string `targets`) injects at `RETURN`,
  cancellable, returning `original + HomeLimitHook.bonus(player.getUUID())`.
- Tests: reflection resolver behaviour against fake classes with the same member names; plugin decisions.

## 11. Feedback and presentation — `com.betterleveling.presentation` (cosmetics lane)

```java
public final class Presentation implements core.feedback.FeedbackSink, core.feedback.ChallengeTracker {
    public Presentation(MinecraftServer server, Supplier<RuleSet> rules);
    public void close();   // removes BossBars, clears caches; afterwards publish/track are no-ops
}
```
- Runtime registers the instance on `NeoForge.EVENT_BUS` at start and unregisters it at stop; it uses instance
  `@SubscribeEvent` methods only (no static listeners). Main thread only.
- It keeps the latest `PlayerStateChanged(view, loadout)` per online player (no service reference) and drops it on
  `PlayerLoggedOutEvent`.
- Feedback order within one commit (service guarantees): `XpGained…`, `ChallengeCompleted…`, `LevelUp`,
  `CosmeticUnlocked…`, `DailyUpdated`, `PlayerStateChanged`. `CoinsGained` arrives after its deposit succeeds;
  the first attempt of a milestone reward names its level.
- Name format: `PlayerEvent.NameFormat` and `PlayerEvent.TabListNameFormat` at `EventPriority.LOWEST` prepend
  badge, title (colors from its definition) before the **existing** display name;
  the name gradient is applied only when the existing name's `getString()` equals the profile name (keeps other
  mods' rank formatting). On `PlayerStateChanged`: `refreshDisplayName()` and `refreshTabListName()`. Respect
  `presentation.nameTags/tabListNames`.
- Join/leave/death: an extra broadcast line rendered from the equipped template (vanilla lines are not suppressed).
- Level up: several level-ups in one commit become one with the last level. With `levelUpTitle` and the popup switch on,
  Better-UI gets `Notices.show` (popup kind, the JSON below); if that returns false the server types a vanilla title
  "Level N" with the first unlock as subtitle. The player also gets the chat line "<name> reached Level N".
  `{"level":N,"oldLevel":N,"unlocks":[{"label","name","colors":[rgb]}],"effectColors":[rgb],"rewards":{"coins",
  "coinDecimals","claimChunks","forceLoadChunks","homes","major","fireworks","unlockCount"}}`
  - `unlocks`: at most 8, titles then badges first, empty when unlock messages are off.
  - `effectColors`: the colors of the equipped LEVEL_UP_EFFECT; omitted when there are none.
  - `rewards`: present only when a milestone was reached; totals over all of them. `coins` is in the smallest currency
    unit with `coinDecimals` decimals and counts only deposits newly queued by this change, so a repeated milestone
    adds none. Rewards of an inactive integration are 0. `major`: a reached milestone level is divisible by 25.
    `fireworks`: `levelUpFireworks` and the player's effects switch both allow them. `unlockCount`: the visible
    unlocks before the cap of 8.
- Level-up sound and fireworks come from the equipped LEVEL_UP_EFFECT (none equipped → vanilla
  `entity.player.levelup` sound, no fireworks), only when the toggle `LEVEL_UP_EFFECTS` is on and config allows.
- Trails: every `trailIntervalTicks` (5–10) process at most `trailMaxPlayersPerTick` players round-robin; skip when
  not moved since the last puff, invisible, spectator or vanished; send particles only to viewers within
  `trailViewDistance` that have `SEE_OTHER_TRAILS` on (the owner always sees their own).
- ActionBar: sum `XpGained`/`CoinsGained` per player over `actionBarAggregateTicks`, then show one line; milestone
  coins are left out when Better-UI was sent a level-up notice whose rewards include coins; toggle
  `XP_ACTIONBAR`. BossBar: shows the tracked slot from the latest `DailyUpdated`; hides 100 ticks after the slot
  completes; toggle `CHALLENGE_BOSSBAR`; tracking is cleared on logout.
- Completion feedback: `ChallengeCompleted` sends the player a chat line with the challenge description and XP
  reward; `CosmeticUnlocked` sends a chat line with the cosmetic's display name (id fallback).

## 12. Service — `com.betterleveling.service` (service lane)

### 12.1 API
```java
public final class GameplayService implements LevelingService, GameplayEventSink, ProgressionViewSource {
    public GameplayService(Storage storage, Executor mainThread, Clock clock, RuleSet rules, ServicePorts ports);
    public void start();                 // main thread, blocking load (§12.2); throws StorageException
    public void tick(long serverTick);   // main thread, every ServerTickEvent.Post
    public void reload(RuleSet rules);   // main thread
    public void stop();                  // main thread; afterwards actions → UNAVAILABLE, no feedback, no port calls
}
```

### 12.2 Caches and start
- One `volatile` immutable state: all players' `ProgressionRecord`, `Loadout`, owned cosmetics and built view
  (`ProgressionViews.build`); online players' today `DailyDay`, `DailyXpTotals` and login streak; lowercase-name index. Replaced
  only in `afterCommit`. `snapshot`, `view`, `findPlayer` and the API read it from any thread.
- `start()`: `transactionBlocking` prune (`xp_daily_ledger` before `today - storage.ledgerRetentionDays`,
  `daily_days` before `today - daily.retentionDays`), load all players, build views; then retry pending coin rows
  (§9) asynchronously.

### 12.3 Events (`accept`, main thread)
- `PlayerJoined`: take `DailyContext(integrations.cobblemon, integrations.ftbQuests, questFrontier.frontier(p))` on
  the main thread (the tx that generates or rerolls adds the player's current level with `withLevel`); one tx: upsert
  progression (new player or name change), load loadout/owned, load or generate
  today (salt 0), load totals, then process the LOGIN claim as an XP grant (§12.4). After commit: feedback, perk
  sync (§12.6), retry the player's pending deposits.
- `PlayerLeft`: drop the online part of the cache (no tx).
- Every other event: `rules.claimFor(event)` present **or** an incomplete assignment of today whose type is in
  `DailyPlanner.matchableBy(event)` → append to that player's buffer; else ignore. `tick()` flushes each non-empty
  buffer as **one transaction per player** processing events in order:
  1. `QuestCompleted`: `questPayouts.insertIfAbsent(...)`; when false the XP claim is skipped (no ledger event), the
     daily progress still applies.
  2. XP grant (§12.4) for the claim.
  3. `planner.apply(day, event)`; for each newly completed assignment: `markPaid`, XP grant with source
     `bonus ? DAILY_BONUS : DAILY_CHALLENGE` and `xpReward`, coin deposit row `CHALLENGE_REWARD` if `coinReward > 0`.
     The planner reports at most one bonus completion per day (§8 bonus claim), so only the first bonus pays.
  4. Persist progression and the day if changed.
- `tick()` also: every 20 ticks, if the game day changed, reload/generate today for every online player (no LOGIN
  XP) and prune; every 6000 ticks retry pending deposits.

### 12.4 XP grant (inside a tx)
`decision = rules.decide(claim, level, totals)`; `xpLedger.add(day, source, granted, 1)`; `totals = totals.plus(...)`;
if granted > 0: `progress = rules.addXp(level, xp, granted)`, `totalXp += granted`, `XpGained` feedback; for each
`rules.milestonesBetween(oldLevel, newLevel)`: coin row MILESTONE_REWARD (coins > 0, economy on) and
`cosmetics.grant(MILESTONE)` per id (`CosmeticUnlocked` when newly granted); `LevelUp` feedback when the level rose.
After commit on the main thread: publish feedback in §11 order, perk sync if the level changed, start deposits.

### 12.5 Actions (`LevelingService`)
Validation uses the cache first, the tx re-validates. Unknown player → `UNKNOWN_PLAYER`; storage BUSY → `BUSY`, other
storage failures → `UNAVAILABLE`/`FAILED`; after `stop()` → `UNAVAILABLE`.
- `purchaseCosmetic`: `purchaseEligibility` → UNKNOWN_TARGET / ALREADY_DONE / NOT_ELIGIBLE / NOT_ELIGIBLE; standalone
  → `ECONOMY_UNAVAILABLE`; else withdraw flow (§9) with effect `grant(PURCHASE)` + `CosmeticUnlocked`.
- `equip(id)`: unknown → UNKNOWN_TARGET; `!canEquip` → NOT_ELIGIBLE; already equipped → ALREADY_DONE. `unequip`,
  `setToggle` analogous. All publish `PlayerStateChanged`.
- `rerollDaily(slot)`: any regular or bonus slot. Player offline or no today → NOT_ELIGIBLE; slot missing → INVALID;
  completed, or a bonus slot once a bonus of the day is completed → NOT_ELIGIBLE; `rerollsUsed >=
  freeRerollsPerDay + rerollsPerDay` → LIMIT_REACHED (one shared limit for all slots). The first
  `freeRerollsPerDay` rerolls of the day are free and move no coins; later rerolls use `rerollPrice` (0 or standalone
  → direct tx, else withdraw flow; a paid reroll that becomes free before applying is refunded). Effect:
  `planner.tryReroll` with a fresh main-thread `DailyContext` (as on join) and salt `rerollsUsed + 1`, then
  `rerollsUsed + 1`, `DailyUpdated`. No replacement → NOT_ELIGIBLE before any withdrawal; `rerollsUsed` is unchanged.
- `purchaseBonusChallenge`: bonus choices are generated automatically (§8) and never bought: offline or no today →
  NOT_ELIGIBLE, otherwise ALREADY_DONE; no coins move, `bonusPrice` is unused.
- Admin (no caps, no permission checks here — commands check):
  `adminAddXp(xp > 0 else INVALID)` → ADMIN XP grant; `adminSetLevel(1..maxLevel else INVALID)` → level set, xp 0,
  totalXp unchanged, milestones between old and new when raised, `LevelUp` when raised; `adminGrantCosmetic` →
  UNKNOWN_TARGET / ALREADY_DONE / grant(ADMIN); `adminResetDailies` → ALREADY_DONE with the day unchanged when
  any assignment of today, bonus included, is `paid`; else delete today's day, regenerate (salt 0) if online.

### 12.6 Perk sync (main thread)
Skipped when `!integrations.ftbChunks`. At most one in flight per player (a request during flight sets a re-run
flag). `actual = chunkPerks.read(p)` (empty → `NO_DATA`); tx read grant;
`plan = PerkReconciler.plan(p, rules.perkTargets(level), grant, actual, now)`; tx upsert `plan.record()`; if
`plan.changed()` call `chunkPerks.write`; if that returns false, tx upsert `PerkReconciler.revert(...)` → `FAILED`.
Runs on join, after any level change, and for `reconcilePerks` (→ APPLIED / IN_SYNC / NO_DATA / UNAVAILABLE /
FAILED). `auditPerks` = tx read grant + `PerkReconciler.audit` without writing.

### 12.7 Tests
Pure, with `InMemoryStorage.direct(TestClocks.fixed())`, `Runnable::run`, `FakeCoinGateway`,
`RecordingFeedbackSink`, `FakeChunkPerkPort`, and real `ConfiguredProgressionRules`/`ConfiguredDailyPlanner`/
`ConfiguredCosmeticCatalog` only after fan-in (until then local fakes of the core interfaces). Cover: join creates
player + dailies + LOGIN once per day, caps, quest uniqueness, daily payout exactly once, day rollover, milestone
coins/cosmetics once across setlevel down/up, purchase success/insufficient/unavailable/crash recovery replay (no
double charge), shared reroll limit on regular and bonus slots, only the first completed bonus pays, standalone free
reroll path, perk first contact and drift, feedback order.

## 13. Runtime — `com.betterleveling.runtime` (runtime lane)

### 13.1 Classes
```java
@Mod("betterleveling") public final class BetterLevelingMod {
    public BetterLevelingMod(IEventBus modBus, ModContainer container);
}
public final class BetterLevelingRuntime implements bridge.ServerContext {
    static BetterLevelingRuntime start(MinecraftServer server) throws Exception;
    void stop();
}
```
`bridge.ServerContext` (Javadoc there) is implemented by `BetterLevelingRuntime` and published through
`bridge.ServerContextHolder`. Runtime is the only lane that names other lanes' concrete classes:
`ConfigService`, `SqliteStorage`, `ConfiguredProgressionRules`, `ConfiguredCosmeticCatalog`, `ConfiguredDailyPlanner`,
`GameplayService`, `Presentation`, `SimpleEconomyCoinGateway`, `FtbQuestsIntegration`, `FtbChunksPerkPort`,
`HomeLimitHook`, `CobblemonIntegration`, `command.BetterLevelingCommands`.

### 13.2 Lifecycle
- Mod constructor: `NeoForge.EVENT_BUS` listeners for server lifecycle and gameplay routing (§13.4);
  `BetterLevelingCommands.register(NeoForge.EVENT_BUS)`.
- `ServerStartingEvent` → `start(server)`:
  1. `config = ConfigService.load(server.getServerDirectory().resolve("config/betterleveling/config.json"))`
  2. `storage = SqliteStorage.open(server.getWorldPath(LevelResource.ROOT).resolve("data/betterleveling/leveling.sqlite"), cfg.storage(), mainThread, Clock.systemUTC())`
  3. `rules = new RuleSet(cfg, new ConfiguredProgressionRules(cfg), new ConfiguredCosmeticCatalog(cfg.cosmetics()), new ConfiguredDailyPlanner(cfg, RegistryTargets.capture(), warn))`, held in a `volatile` field. `bridge.RegistryTargets` is an immutable copy of the item, block and entity ids and tags; `warn` logs at WARN.
  4. Integrations (§13.3) with `sink = this::dispatch` (forwards to the service once step 6 assigned it, drops
     events before that) → `IntegrationStatus`.
  5. `presentation = new Presentation(server, this::rules)`; register on `NeoForge.EVENT_BUS`.
  6. `service = new GameplayService(storage, mainThread, clock, rules, new ServicePorts(coins, presentation, chunkPerks, quests, status))`; `service.start()`.
  7. `HomeLimitHook.install(uuid -> service.view(uuid).map(v -> rules().progression().perkTargets(v.level()).homes()).orElse(0))` when `status.ftbEssentialsHomes()`.
  8. `ApiInstaller.install(service)`; `ServerContextHolder.install(this)`.
  Any exception: log ERROR, undo what was done in reverse, no runtime (commands reply "Better Leveling is
  unavailable"). Startup never crashes the server.
- `ServerStoppingEvent` → `stop()`: switch `mainThread` to inline; `ServerContextHolder.clear`,
  `ApiInstaller.uninstall`, `HomeLimitHook.clear`, close integrations, `service.stop()`, unregister and close
  presentation.
- `ServerStoppedEvent`: `storage.shutdown(cfg.storage().shutdownTimeout())`.
- `reload()` (main thread): `config.reload()`; on success build a new `RuleSet`, swap it, `service.reload(rules)`,
  `quests.invalidate()`; return `ReloadOutcome`. On `ConfigException` keep everything and return failure.
- Datapack reload (main thread): rebuild only the daily planner with a new `RegistryTargets.capture()`, swap the
  `RuleSet` and call `service.reload(rules)`.

### 13.3 Optional integration guards
Each integration is active iff `cfg.integrations().<x>` ∧ `ModList.get().isLoaded(<modid>)` ∧ wiring succeeded:

| Integration | Mod id | Wiring | Fallback |
|---|---|---|---|
| economy | `simpleeconomy` | `new SimpleEconomyCoinGateway()` | `CoinGateway.unavailable()` |
| quests | `ftbquests` | `FtbQuestsIntegration.create(server, sink)` | `QuestFrontierProvider.none()` |
| chunks | `ftbchunks` | `FtbChunksPerkPort.create(server)` | `ChunkPerkPort.unavailable()` |
| homes | `ftbessentials` | `HomeLimitHook.mixinApplied()` | hook not installed |
| cobblemon | `cobblemon` | `CobblemonIntegration.create(server, sink)` | none |

The guard expression must be evaluated before any class of that integration package is loaded (keep each wiring
call in its own small runtime method). The `sink` argument is the runtime's `dispatch` method (§13.2 step 4).

### 13.4 Gameplay routing (main thread, real non-fake `ServerPlayer`s in survival/adventure only)
| NeoForge event | Emits |
|---|---|
| `PlayerEvent.PlayerLoggedInEvent` | `PlayerJoined(uuid, name)` |
| `PlayerEvent.PlayerLoggedOutEvent` | `PlayerLeft`; drop AFK/placed state of the player |
| `ServerTickEvent.Post` | `service.tick(server.getTickCount())`; AFK accounting every 20 ticks |
| `PlayerEvent.ItemCraftedEvent` | `ItemCrafted(id, stack count)` |
| `ItemEntityPickupEvent.Post` | `ItemObtained(id, picked count)`; skip items the same player threw |
| `BlockEvent.BreakEvent` (`LOWEST`, not canceled) | `BlockMined(id)` unless the position is in the placed-block tracker |
| `BlockEvent.EntityPlaceEvent` | record position in the placed-block tracker (bounded LRU, 100 000 per dimension) |
| `LivingDeathEvent` | `MobKilled(id, category == MONSTER)` when the killer is a player, the victim is not a player and was not spawned by a spawner/trial spawner |

Anti-AFK: a player is active in a second if they rotated, interacted, chatted, attacked, broke
or placed within the last `activeTime.afkTimeoutSeconds`. Active seconds accumulate; each full
`intervalMinutes · 60` seconds emits `ActivePlaytime(intervalMinutes)`.

## 14. Event sources — `integration.quests` (ftb lane), `integration.cobblemon` (cobble lane)

```java
public final class FtbQuestsIntegration implements QuestFrontierProvider, AutoCloseable {
    public static Optional<FtbQuestsIntegration> create(MinecraftServer server, GameplayEventSink sink);
    public void invalidate();   // drop the cached quest graph; rebuilt lazily once
    @Override public void close();  // unregister listeners
}
public final class CobblemonIntegration implements AutoCloseable {
    public static Optional<CobblemonIntegration> create(MinecraftServer server, GameplayEventSink sink);
    @Override public void close();  // unsubscribe
}
```
- Both: reflection only, isolated in their package; a failed lookup returns `Optional.empty()` with one WARN. Every
  callback hops with `server.execute(...)` (unless already on the server thread) and then calls `sink.accept`.
- FTB Quests: `ObjectCompletedEvent.QUEST` → `QuestCompleted(player, quest.getCodeString(), tier)` for every
  **online** member of the completing team. Tier = dependency depth in the cached graph: 0–1 → 1, 2–3 → 2, 4–6 → 3,
  7–10 → 4, > 10 → 5. Frontier = quests with `!isCompleted && areDependenciesComplete && isVisible &&
  !isExcludedByOtherQuestline` for the player's team, in chapter then quest order; never `canStartTasks`. The graph
  is cached once per FTB file load and on `invalidate()`.
- Cobblemon: `POKEMON_CAPTURED` → `PokemonCaught(species, types, shiny)`; `BATTLE_VICTORY` with the player among
  winners → `PokemonBattleWon(WILD|NPC)` by the loser actor type (PvP ignored) and only when `!wasWildCapture`;
  `EVOLUTION_COMPLETE` → `PokemonEvolved`; `HATCH_EGG_POST` → `EggHatched`; `POKEDEX_DATA_CHANGED_POST` for a newly
  registered species → `PokedexEntryAdded`.
- Exact member names are verified against the real jars by the lane and recorded in its tests/README notes.

## 15. Commands and menus — `com.betterleveling.command`, `ui` (ui lane)

```java
public final class BetterLevelingCommands {
    public static void register(IEventBus gameBus);   // RegisterCommandsEvent + PermissionGatherEvent.Nodes
}
public final class Permissions { /* NeoForge PermissionAPI Boolean nodes */ }
```
Nodes: `betterleveling.level`, `betterleveling.today`, `betterleveling.dailies`, `betterleveling.wardrobe`, `betterleveling.perks.self`
(default true); `betterleveling.perks.others`, `betterleveling.admin`, `betterleveling.reload` (default permission
level 2). Console is always allowed. Commands resolve `ServerContextHolder.current()` at execution.

| Command | Action |
|---|---|
| `/level` | overview menu |
| `/level perks audit [player]`, `/level perks reconcile [player]` | `auditPerks` / `reconcilePerks`; other players need `perks.others` |
| `/today` | unified summary menu: daily login claim and streak, remaining daily XP and XP to next level, reset timer, daily challenges and rerolls; links to `/dailies` |
| `/dailies` | dailies menu: progress, the bonus choices (first completed one pays; the rest show as closed), reroll of any incomplete slot (free rerolls first, then paid, shared limit), track/untrack (`ChallengeTracker`); no bonus purchase |
| `/wardrobe` | every catalog cosmetic: owned/locked/price, purchase, equip/unequip, toggles |
| `/betterleveling reload` | `ServerContext.reload()` |
| `/leveladmin addxp <player> <amount>`, `setlevel <player> <level>`, `grantcosmetic <player> <cosmeticId>`, `resetdailies <player>` | admin actions |

`<player>`: online name first, else `LevelingService.findPlayer`. Menus are vanilla `ChestMenu` subclasses that
override `clicked` (never moves items, including shift/number/drag/double-click), `quickMoveStack` → `EMPTY`; they
read only the snapshot. An action's future completes on the main thread; the menu then checks the player is still
connected and the menu still open before redrawing. Text uses `bridge.TextGradients`.

## 16. Testing conventions
- JUnit 5. Pure lanes never start Minecraft. Shared helpers live in `src/test/java/com/betterleveling/core/testkit`
  (contracts lane): `InMemoryStorage`, `StorageContractTest`, `FakeCoinGateway` (SimpleEconomy-like idempotency),
  `RecordingFeedbackSink`, `FakeChunkPerkPort`, `TestClocks` (`2026-12-15T12:00Z`).
- Lanes write tests only under their own test packages; parallel lanes do not run the full Gradle build (one unified
  `./gradlew clean test build` runs at fan-in).
- MC-lane tests cover pure logic extracted into package-private helpers (reflection resolvers, trackers, menu layout).

## 17. Build requirements (build lane, checked at fan-in)
`neoforge.mods.toml` registers `[[mixins]] config = "betterleveling.mixins.json"`, declares `simpleeconomy`,
`ftbquests`, `ftbchunks`, `ftbessentials`, `cobblemon` as `type = "optional"`, and the mod is server-side only
(vanilla clients accepted). `org.xerial:sqlite-jdbc` is never `jarJar`/`include`d (another mod exporting `org.sqlite`
would clash with it as a JPMS module): the `embeddedDriver` configuration packs it as the plain resource
`META-INF/embedded/sqlite-jdbc.jar`, which `storage.SqliteDriver` extracts (cached by SHA-256) and loads once per JVM
in a child-first `URLClassLoader` (`org.sqlite.*` only from that jar; `java.*`, `javax.*`, `org.slf4j.*` from the
parent), connecting through `Driver.connect`, never `DriverManager`. SimpleEconomy is `compileOnly`
from the local jar and must not be packaged.
