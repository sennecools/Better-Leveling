package com.betterleveling.service;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.api.internal.ProgressionViewSource;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyContext;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.daily.DailyPlanner;
import com.betterleveling.core.economy.CoinDirection;
import com.betterleveling.core.economy.CoinKeys;
import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinResult;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.economy.CoinTxStatus;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.event.GameplayEventSink;
import com.betterleveling.core.feedback.Feedback;
import com.betterleveling.core.perk.PerkReport;
import com.betterleveling.core.progression.ProgressionRecord;
import com.betterleveling.core.progression.XpClaim;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.service.ActionResult;
import com.betterleveling.core.service.LevelingService;
import com.betterleveling.core.service.PlayerSnapshot;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.core.service.ServicePorts;
import com.betterleveling.core.storage.Storage;
import com.betterleveling.core.storage.StorageException;
import com.betterleveling.core.storage.Tx;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Gameplay orchestration over one Storage; CONTRACTS.md section 12. */
public final class GameplayService implements LevelingService, GameplayEventSink, ProgressionViewSource {

    private static final Logger LOG = LoggerFactory.getLogger(GameplayService.class);
    private static final long DAY_CHECK_TICKS = 20;
    private static final long RETRY_TICKS = 6000;

    private final Storage storage;
    private final Executor mainThread;
    private final Clock clock;
    private final ServicePorts ports;
    private final PerkSync perks;
    private final Object stateLock = new Object();
    private final Set<UUID> online = ConcurrentHashMap.newKeySet();
    private final Set<String> coinsInFlight = ConcurrentHashMap.newKeySet();
    private final Map<UUID, List<GameplayEvent>> buffers = new LinkedHashMap<>();
    private final Map<UUID, List<EarlyEvent>> early = new LinkedHashMap<>();
    private volatile RuleSet rules;
    private volatile ServiceState state = ServiceState.EMPTY;
    private volatile boolean started;
    private volatile boolean stopped;
    private LocalDate currentDay;
    private long lastTick;

    private record EarlyEvent(GameplayEvent.QuestCompleted event, long arrivedTick) {
    }

    private record Outcome(ActionResult result, PlayerWork.Commit commit) {
    }

    private record Reservation(ActionResult result, CoinTransaction row) {
    }

    private record Joined(PlayerWork.Commit commit, List<CoinTransaction> pendingDeposits) {
    }

    public GameplayService(Storage storage, Executor mainThread, Clock clock, RuleSet rules, ServicePorts ports) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.mainThread = Objects.requireNonNull(mainThread, "mainThread");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.rules = Objects.requireNonNull(rules, "rules");
        this.ports = Objects.requireNonNull(ports, "ports");
        this.perks = new PerkSync(storage, ports.chunkPerks(), ports.integrations().ftbChunks(), () -> this.rules,
                () -> this.stopped);
    }

    // lifecycle

    public void start() {
        if (started) {
            throw new IllegalStateException("already started");
        }
        RuleSet ruleSet = rules;
        LocalDate today = today();
        storage.transactionBlocking("start", tx -> {
            prune(tx, ruleSet, today);
            Map<UUID, Loadout> loadouts = tx.cosmetics().allLoadouts();
            Map<UUID, List<OwnedCosmetic>> owned = tx.cosmetics().allOwned();
            Map<UUID, ServiceState.PlayerEntry> players = new HashMap<>();
            for (ProgressionRecord record : tx.progression().all()) {
                UUID id = record.player();
                players.put(id, ServiceState.PlayerEntry.build(record, loadouts.getOrDefault(id, Loadout.EMPTY),
                        owned.getOrDefault(id, List.of()), ruleSet));
            }
            ServiceState loaded = ServiceState.of(players);
            tx.afterCommit(() -> update(s -> loaded));
            return null;
        });
        currentDay = today;
        started = true;
        mainThread.execute(this::retryPending);
    }

    public void tick(long serverTick) {
        if (!active()) {
            return;
        }
        early.values().removeIf(list -> {
            list.removeIf(e -> e.arrivedTick() < serverTick);
            return list.isEmpty();
        });
        lastTick = serverTick;
        if (serverTick % DAY_CHECK_TICKS == 0) {
            checkDay();
        }
        flush();
        if (serverTick % RETRY_TICKS == 0) {
            retryPending();
        }
    }

    public void reload(RuleSet next) {
        rules = Objects.requireNonNull(next, "rules");
        update(s -> s.rebuilt(next));
        if (!active()) {
            return;
        }
        ServiceState current = state;
        for (UUID player : online) {
            current.player(player).ifPresent(e -> ports.feedback()
                    .publish(new Feedback.PlayerStateChanged(player, e.view(), e.loadout())));
        }
    }

    /** Buffered events are still committed (queued before storage shutdown drains); no feedback or port calls. */
    public void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        early.clear();
        if (started) {
            flush();
        }
    }

    // reads

    @Override
    public Optional<PlayerSnapshot> snapshot(UUID player) {
        return state.snapshot(Objects.requireNonNull(player, "player"));
    }

    @Override
    public Optional<PlayerProgressionView> view(UUID player) {
        return state.player(Objects.requireNonNull(player, "player")).map(ServiceState.PlayerEntry::view);
    }

    @Override
    public Optional<UUID> findPlayer(String name) {
        return state.find(Objects.requireNonNull(name, "name"));
    }

    // events

    @Override
    public void accept(GameplayEvent event) {
        Objects.requireNonNull(event, "event");
        if (!active()) {
            return;
        }
        switch (event) {
            case GameplayEvent.PlayerJoined joined -> join(joined);
            case GameplayEvent.PlayerLeft left -> leave(left.player());
            default -> buffer(event);
        }
    }

    private void join(GameplayEvent.PlayerJoined event) {
        UUID player = event.player();
        online.add(player);
        DailyContext context = context(player);
        RuleSet ruleSet = rules;
        LocalDate today = today();
        boolean economy = economy();
        List<GameplayEvent.QuestCompleted> quests = early.getOrDefault(player, List.of()).stream()
                .map(EarlyEvent::event).toList();
        early.remove(player);
        storage.transaction("join", tx -> {
            PlayerWork work = PlayerWork.join(tx, ruleSet, economy, today, player, event.name());
            work.ensureDay(context);
            ruleSet.progression().claimFor(event).ifPresent(work::grant);
            quests.forEach(work::process);
            PlayerWork.Commit commit = commit(tx, work);
            List<CoinTransaction> pending = !economy ? List.of() : tx.coinTransactions().pending().stream()
                    .filter(t -> t.player().equals(player) && t.direction() == CoinDirection.DEPOSIT)
                    .toList();
            return new Joined(commit, pending);
        }).whenComplete((joined, error) -> {
            if (error != null) {
                LOG.error("Loading player {} failed", player, unwrap(error));
                return;
            }
            afterCommit(joined.commit());
            perks.sync(player);
            joined.pendingDeposits().forEach(this::startDeposit);
        });
    }

    private void leave(UUID player) {
        List<GameplayEvent> pending = buffers.remove(player);
        if (pending != null) {
            flush(player, pending);
        }
        online.remove(player);
        update(s -> s.withoutOnline(player));
    }

    private void buffer(GameplayEvent event) {
        UUID player = event.player();
        if (!online.contains(player)) {
            if (event instanceof GameplayEvent.QuestCompleted quest) {
                early.computeIfAbsent(player, p -> new ArrayList<>()).add(new EarlyEvent(quest, lastTick));
            }
            return;
        }
        if (rules.progression().claimFor(event).isEmpty() && !matchesToday(player, event)) {
            return;
        }
        buffers.computeIfAbsent(player, p -> new ArrayList<>()).add(event);
    }

    private boolean matchesToday(UUID player, GameplayEvent event) {
        List<ChallengeType> types = DailyPlanner.matchableBy(event);
        return !types.isEmpty() && state.onlineEntry(player)
                .flatMap(ServiceState.OnlineEntry::today)
                .map(day -> day.assignments().stream().anyMatch(a -> !a.completed() && types.contains(a.type())))
                .orElse(false);
    }

    private void flush() {
        if (buffers.isEmpty()) {
            return;
        }
        Map<UUID, List<GameplayEvent>> batch = new LinkedHashMap<>(buffers);
        buffers.clear();
        batch.forEach(this::flush);
    }

    private void flush(UUID player, List<GameplayEvent> events) {
        RuleSet ruleSet = rules;
        LocalDate today = today();
        boolean economy = economy();
        storage.transaction("events", tx -> PlayerWork.load(tx, ruleSet, economy, today, player)
                .map(work -> {
                    events.forEach(work::process);
                    return commit(tx, work);
                })
                .orElse(null))
                .whenComplete((commit, error) -> {
                    if (error != null) {
                        LOG.warn("Dropped {} gameplay events of {}", events.size(), player, unwrap(error));
                    } else if (commit != null) {
                        afterCommit(commit);
                    }
                });
    }

    private void checkDay() {
        LocalDate today = today();
        if (today.equals(currentDay)) {
            return;
        }
        currentDay = today;
        RuleSet ruleSet = rules;
        storage.transaction("prune", tx -> {
            prune(tx, ruleSet, today);
            return null;
        }).exceptionally(e -> {
            LOG.warn("Pruning old rows failed", unwrap(e));
            return null;
        });
        for (UUID player : List.copyOf(online)) {
            DailyContext context = context(player);
            run("rollover", player, work -> {
                work.ensureDay(context);
                return ActionResult.SUCCESS;
            });
        }
    }

    private static void prune(Tx tx, RuleSet ruleSet, LocalDate today) {
        tx.xpLedger().deleteBefore(today.minusDays(ruleSet.config().storage().ledgerRetentionDays()));
        tx.dailies().deleteBefore(today.minusDays(ruleSet.config().daily().retentionDays()));
    }

    // actions

    @Override
    public CompletableFuture<ActionResult> purchaseCosmetic(UUID player, String cosmeticId) {
        Objects.requireNonNull(cosmeticId, "cosmeticId");
        Optional<ActionResult> rejected = precheck(player);
        if (rejected.isPresent()) {
            return done(rejected.get());
        }
        ServiceState.PlayerEntry entry = state.player(player).orElseThrow();
        CosmeticCatalog catalog = rules.cosmetics();
        ActionResult eligible = PurchaseEffect.checkPurchase(catalog, cosmeticId, entry.record().level(),
                entry.ownedIds());
        if (eligible != ActionResult.SUCCESS) {
            return done(eligible);
        }
        if (!economy()) {
            return done(ActionResult.ECONOMY_UNAVAILABLE);
        }
        long price = catalog.find(cosmeticId).map(CosmeticDefinition::price).orElseThrow();
        return purchase(player, new PurchaseEffect.Cosmetic(cosmeticId), price);
    }

    @Override
    public CompletableFuture<ActionResult> equip(UUID player, String cosmeticId) {
        Objects.requireNonNull(cosmeticId, "cosmeticId");
        return action("equip", player, work -> {
            Optional<CosmeticDefinition> def = work.rules().cosmetics().find(cosmeticId);
            if (def.isEmpty()) {
                return ActionResult.UNKNOWN_TARGET;
            }
            CosmeticCategory category = def.get().category();
            if (!work.rules().cosmetics().canEquip(cosmeticId, category, Set.copyOf(work.ownedIds()))) {
                return ActionResult.NOT_ELIGIBLE;
            }
            if (work.loadout().equipped(category).filter(cosmeticId::equals).isPresent()) {
                return ActionResult.ALREADY_DONE;
            }
            work.setLoadout(work.loadout().withEquipped(category, Optional.of(cosmeticId)));
            return ActionResult.SUCCESS;
        });
    }

    @Override
    public CompletableFuture<ActionResult> unequip(UUID player, CosmeticCategory category) {
        Objects.requireNonNull(category, "category");
        return action("unequip", player, work -> {
            if (work.loadout().equipped(category).isEmpty()) {
                return ActionResult.ALREADY_DONE;
            }
            work.setLoadout(work.loadout().withEquipped(category, Optional.empty()));
            return ActionResult.SUCCESS;
        });
    }

    @Override
    public CompletableFuture<ActionResult> setToggle(UUID player, CosmeticToggle toggle, boolean enabled) {
        Objects.requireNonNull(toggle, "toggle");
        return action("toggle", player, work -> {
            if (work.loadout().enabled(toggle) == enabled) {
                return ActionResult.ALREADY_DONE;
            }
            work.setLoadout(work.loadout().withToggle(toggle, enabled));
            return ActionResult.SUCCESS;
        });
    }

    @Override
    public CompletableFuture<ActionResult> rerollDaily(UUID player, int slot) {
        Optional<ActionResult> rejected = precheck(player);
        if (rejected.isPresent()) {
            return done(rejected.get());
        }
        Optional<DailyDay> today = onlineToday(player);
        RuleSet ruleSet = rules;
        DailyConfig daily = ruleSet.config().daily();
        ActionResult valid = PurchaseEffect.checkReroll(today, slot, daily, false,
                today.map(DailyDay::rerollsUsed).orElse(-1));
        if (valid != ActionResult.SUCCESS) {
            return done(valid);
        }
        int used = today.get().rerollsUsed();
        boolean paid = !daily.isFreeReroll(used) && economy() && daily.rerollPrice() > 0;
        PurchaseEffect effect = new PurchaseEffect.Reroll(today.get().day(), slot, context(player), paid, used);
        long price = paid ? daily.rerollPrice() : 0;
        if (!paid) {
            return action("reroll", player, effect::checkAndApply);
        }
        return purchase(player, effect, price);
    }

    @Override
    public CompletableFuture<ActionResult> purchaseBonusChallenge(UUID player) {
        Optional<ActionResult> rejected = precheck(player);
        if (rejected.isPresent()) {
            return done(rejected.get());
        }
        return done(onlineToday(player).isEmpty() ? ActionResult.NOT_ELIGIBLE : ActionResult.ALREADY_DONE);
    }

    @Override
    public CompletableFuture<ActionResult> adminAddXp(UUID player, long xp) {
        if (xp <= 0) {
            return done(ActionResult.INVALID);
        }
        return action("admin-xp", player, work -> {
            work.grant(new XpClaim(XpSource.ADMIN, xp));
            return ActionResult.SUCCESS;
        });
    }

    @Override
    public CompletableFuture<ActionResult> adminSetLevel(UUID player, int level) {
        if (level < 1 || level > rules.progression().maxLevel()) {
            return done(ActionResult.INVALID);
        }
        return action("admin-level", player, work -> {
            work.setLevel(level);
            return ActionResult.SUCCESS;
        });
    }

    @Override
    public CompletableFuture<ActionResult> adminGrantCosmetic(UUID player, String cosmeticId) {
        Objects.requireNonNull(cosmeticId, "cosmeticId");
        return action("admin-cosmetic", player, work -> {
            if (work.rules().cosmetics().find(cosmeticId).isEmpty()) {
                return ActionResult.UNKNOWN_TARGET;
            }
            return work.grantCosmetic(cosmeticId, CosmeticSource.ADMIN)
                    ? ActionResult.SUCCESS : ActionResult.ALREADY_DONE;
        });
    }

    @Override
    public CompletableFuture<ActionResult> adminResetDailies(UUID player) {
        Optional<ActionResult> rejected = precheck(player);
        if (rejected.isPresent()) {
            return done(rejected.get());
        }
        Optional<DailyContext> context = online.contains(player) ? Optional.of(context(player)) : Optional.empty();
        return run("admin-dailies", player, work -> {
            if (work.day().stream().flatMap(day -> day.assignments().stream()).anyMatch(a -> a.paid())) {
                return ActionResult.ALREADY_DONE;
            }
            work.deleteDay();
            context.ifPresent(work::ensureDay);
            return ActionResult.SUCCESS;
        });
    }

    @Override
    public CompletableFuture<PerkReport> auditPerks(UUID player) {
        Objects.requireNonNull(player, "player");
        return perks.audit(player);
    }

    @Override
    public CompletableFuture<PerkReport> reconcilePerks(UUID player) {
        Objects.requireNonNull(player, "player");
        return perks.sync(player);
    }

    // transactions

    private Optional<ActionResult> precheck(UUID player) {
        Objects.requireNonNull(player, "player");
        if (!active()) {
            return Optional.of(ActionResult.UNAVAILABLE);
        }
        return state.player(player).isEmpty() ? Optional.of(ActionResult.UNKNOWN_PLAYER) : Optional.empty();
    }

    private CompletableFuture<ActionResult> action(String operation, UUID player,
                                                   Function<PlayerWork, ActionResult> body) {
        Optional<ActionResult> rejected = precheck(player);
        return rejected.isPresent() ? done(rejected.get()) : run(operation, player, body);
    }

    /** One PlayerWork transaction; rolled back unless the body succeeds. */
    private CompletableFuture<ActionResult> run(String operation, UUID player,
                                                Function<PlayerWork, ActionResult> body) {
        RuleSet ruleSet = rules;
        LocalDate today = today();
        boolean economy = economy();
        return storage.transaction(operation, tx -> {
            Optional<PlayerWork> work = PlayerWork.load(tx, ruleSet, economy, today, player);
            if (work.isEmpty()) {
                return new Outcome(ActionResult.UNKNOWN_PLAYER, null);
            }
            ActionResult result = body.apply(work.get());
            if (result != ActionResult.SUCCESS) {
                tx.setRollbackOnly();
                return new Outcome(result, null);
            }
            return new Outcome(result, commit(tx, work.get()));
        }).handle((outcome, error) -> {
            if (error != null) {
                return failure(operation, error);
            }
            if (outcome.commit() != null) {
                afterCommit(outcome.commit());
            }
            return outcome.result();
        });
    }

    private PlayerWork.Commit commit(Tx tx, PlayerWork work) {
        PlayerWork.Commit commit = work.finish();
        tx.afterCommit(() -> update(s -> {
            ServiceState next = s.withPlayer(commit.entry());
            return online.contains(commit.player()) ? next.withOnline(commit.player(), commit.online()) : next;
        }));
        return commit;
    }

    /** Main thread after COMMIT: feedback in CONTRACTS.md 11 order, deposits, perk sync on level change. */
    private void afterCommit(PlayerWork.Commit commit) {
        if (stopped) {
            return;
        }
        if (online.contains(commit.player())) {
            commit.feedback().forEach(ports.feedback()::publish);
        }
        commit.deposits().forEach(this::startDeposit);
        if (commit.levelChanged()) {
            perks.sync(commit.player());
        }
    }

    // coins, CONTRACTS.md 9

    private CompletableFuture<ActionResult> purchase(UUID player, PurchaseEffect effect, long amount) {
        RuleSet ruleSet = rules;
        LocalDate today = today();
        return storage.transaction("purchase-reserve", tx -> {
            Optional<PlayerWork> work = PlayerWork.load(tx, ruleSet, true, today, player);
            if (work.isEmpty()) {
                return new Reservation(ActionResult.UNKNOWN_PLAYER, null);
            }
            ActionResult valid = effect.check(work.get());
            if (valid != ActionResult.SUCCESS) {
                return new Reservation(valid, null);
            }
            boolean pending = tx.coinTransactions().byPlayer(player, effect.purpose()).stream()
                    .anyMatch(t -> t.status() == CoinTxStatus.PENDING && t.target().equals(effect.target()));
            if (pending) {
                return new Reservation(ActionResult.IN_PROGRESS, null);
            }
            CoinTransaction row = CoinTransaction.pending(CoinKeys.purchase(UUID.randomUUID()), player,
                    effect.purpose(), effect.target(), amount, tx.now());
            tx.coinTransactions().insertIfAbsent(row);
            tx.afterCommit(() -> coinsInFlight.add(row.key()));
            return new Reservation(ActionResult.SUCCESS, row);
        }).handle((reservation, error) -> {
            if (error != null) {
                return done(failure("purchase-reserve", error));
            }
            return reservation.row() == null ? done(reservation.result())
                    : withdraw(reservation.row(), effect, false);
        }).thenCompose(Function.identity());
    }

    /** Steps 2-3; recovery keeps the row PENDING on a retryable result instead of failing it. */
    private CompletableFuture<ActionResult> withdraw(CoinTransaction row, PurchaseEffect effect, boolean recovery) {
        if (stopped) {
            coinsInFlight.remove(row.key());
            return done(ActionResult.UNAVAILABLE);
        }
        return call(() -> ports.coins().withdraw(row.player(), row.amount(), effect.reason(), row.key()))
                .thenCompose(result -> settleWithdraw(row, effect, result, recovery))
                .whenComplete((result, error) -> coinsInFlight.remove(row.key()));
    }

    private CompletableFuture<ActionResult> settleWithdraw(CoinTransaction row, PurchaseEffect effect,
                                                           CoinResult result, boolean recovery) {
        RuleSet ruleSet = rules;
        LocalDate today = today();
        return storage.transaction("purchase-settle", tx -> {
            Optional<CoinTransaction> current = tx.coinTransactions().find(row.key());
            if (current.isEmpty() || current.get().status() != CoinTxStatus.PENDING) {
                return new Outcome(ActionResult.ALREADY_DONE, null);
            }
            CoinTransaction journal = current.get();
            if (result != CoinResult.SUCCESS) {
                if (recovery && !result.terminal()) {
                    tx.coinTransactions().update(journal.withAttempt(tx.now()));
                } else {
                    tx.coinTransactions().update(journal.withAttempt(tx.now()).withStatus(CoinTxStatus.FAILED,
                            tx.now()));
                }
                return new Outcome(withdrawFailure(result), null);
            }
            PlayerWork work = PlayerWork.load(tx, ruleSet, true, today, row.player()).orElseThrow();
            ActionResult applies = effect.check(work);
            if (applies == ActionResult.SUCCESS) {
                effect.apply(work);
                tx.coinTransactions().update(journal.withStatus(CoinTxStatus.COMPLETED, tx.now()));
            } else {
                LOG.warn("Refunding {} of {}: {} no longer applies ({})", row.key(), row.player(), effect.target(),
                        applies);
                tx.coinTransactions().update(journal.withStatus(CoinTxStatus.REFUNDED, tx.now()));
                work.deposit(CoinPurpose.REFUND, CoinKeys.refund(row.key()), row.key(), row.amount());
            }
            return new Outcome(applies, commit(tx, work));
        }).handle((outcome, error) -> {
            if (error != null) {
                return failure("purchase-settle", error);
            }
            if (outcome.commit() != null) {
                afterCommit(outcome.commit());
            }
            return outcome.result();
        });
    }

    private static ActionResult withdrawFailure(CoinResult result) {
        return switch (result) {
            case INSUFFICIENT_FUNDS -> ActionResult.INSUFFICIENT_FUNDS;
            case UNAVAILABLE -> ActionResult.ECONOMY_UNAVAILABLE;
            case BUSY -> ActionResult.BUSY;
            default -> ActionResult.FAILED;
        };
    }

    private void startDeposit(CoinTransaction row) {
        if (stopped || !economy() || !coinsInFlight.add(row.key())) {
            return;
        }
        call(() -> ports.coins().deposit(row.player(), row.amount(), reason(row), row.key()))
                .thenCompose(result -> storage.transaction("coin-deposit", tx -> settleDeposit(tx, row, result)))
                .whenComplete((completed, error) -> {
                    coinsInFlight.remove(row.key());
                    if (error != null) {
                        LOG.warn("Recording deposit {} failed; it stays pending", row.key(), unwrap(error));
                    } else if (completed && !stopped && online.contains(row.player())) {
                        ports.feedback().publish(new Feedback.CoinsGained(row.player(), row.amount(),
                                ports.coins().format(row.amount()), freshMilestone(row)));
                    }
                });
    }

    private static boolean settleDeposit(Tx tx, CoinTransaction row, CoinResult result) {
        Optional<CoinTransaction> current = tx.coinTransactions().find(row.key());
        if (current.isEmpty() || current.get().status() != CoinTxStatus.PENDING) {
            return false;
        }
        CoinTransaction journal = current.get().withAttempt(tx.now());
        if (result == CoinResult.SUCCESS) {
            tx.coinTransactions().update(journal.withStatus(CoinTxStatus.COMPLETED, tx.now()));
            return true;
        }
        if (result.terminal()) {
            LOG.error("Deposit {} of {} to {} rejected: {}", row.key(), row.amount(), row.player(), result);
            tx.coinTransactions().update(journal.withStatus(CoinTxStatus.FAILED, tx.now()));
        } else {
            tx.coinTransactions().update(journal);
        }
        return false;
    }

    // A retried reward arrives long after its level-up, so it counts as ordinary coins.
    private static OptionalInt freshMilestone(CoinTransaction row) {
        return row.purpose() == CoinPurpose.MILESTONE_REWARD && row.attempts() == 0
                ? OptionalInt.of(Integer.parseInt(row.target())) : OptionalInt.empty();
    }

    static String reason(CoinTransaction row) {
        return switch (row.purpose()) {
            case MILESTONE_REWARD -> "Better Leveling: level " + row.target() + " milestone";
            case CHALLENGE_REWARD -> "Better Leveling: daily challenge";
            case REFUND -> "Better Leveling: refund";
            case COSMETIC_PURCHASE -> "Better Leveling: cosmetic " + row.target();
            case REROLL_PURCHASE -> "Better Leveling: daily reroll";
            case BONUS_PURCHASE -> "Better Leveling: bonus challenge";
        };
    }

    /** Pending deposits are re-sent; pending withdraws replay their key (CONTRACTS.md 9 step 4). */
    private void retryPending() {
        if (!active() || !economy()) {
            return;
        }
        storage.transaction("coin-pending", tx -> tx.coinTransactions().pending()).whenComplete((rows, error) -> {
            if (error != null) {
                LOG.warn("Reading pending coin transactions failed", unwrap(error));
                return;
            }
            for (CoinTransaction row : rows) {
                if (row.direction() == CoinDirection.DEPOSIT) {
                    startDeposit(row);
                } else if (!stopped && coinsInFlight.add(row.key())) {
                    recover(row);
                }
            }
        });
    }

    private void recover(CoinTransaction row) {
        Optional<PurchaseEffect> effect = PurchaseEffect.of(row, this::context);
        if (effect.isEmpty()) {
            coinsInFlight.remove(row.key());
            LOG.error("Pending withdraw {} ({}) cannot be recovered; check SimpleEconomy key api:{}", row.key(),
                    row.purpose(), row.key());
            return;
        }
        withdraw(row, effect.get(), true).whenComplete((result, error) -> {
            if (error != null) {
                LOG.warn("Recovering withdraw {} failed", row.key(), unwrap(error));
            }
        });
    }

    // helpers

    private boolean active() {
        return started && !stopped;
    }

    private boolean economy() {
        return ports.integrations().simpleEconomy();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(rules.config().daily().zone()));
    }

    private DailyContext context(UUID player) {
        return new DailyContext(ports.integrations().cobblemon(), ports.integrations().ftbQuests(),
                ports.questFrontier().frontier(player));
    }

    private Optional<DailyDay> onlineToday(UUID player) {
        if (!online.contains(player)) {
            return Optional.empty();
        }
        return state.onlineEntry(player).flatMap(ServiceState.OnlineEntry::today);
    }

    private void update(UnaryOperator<ServiceState> change) {
        synchronized (stateLock) {
            state = change.apply(state);
        }
    }

    private static CompletableFuture<CoinResult> call(Supplier<CompletableFuture<CoinResult>> c) {
        try {
            return c.get().exceptionally(e -> {
                LOG.error("Coin gateway completed exceptionally", e);
                return CoinResult.FAILED;
            });
        } catch (RuntimeException e) {
            LOG.error("Coin gateway threw", e);
            return CompletableFuture.completedFuture(CoinResult.FAILED);
        }
    }

    private static <T> CompletableFuture<T> done(T value) {
        return CompletableFuture.completedFuture(value);
    }

    private static ActionResult failure(String operation, Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof StorageException storageError) {
            LOG.warn("{} failed: {}", operation, storageError.getMessage());
            return switch (storageError.kind()) {
                case BUSY -> ActionResult.BUSY;
                case UNAVAILABLE -> ActionResult.UNAVAILABLE;
                case FAILED, CONSTRAINT -> ActionResult.FAILED;
            };
        }
        LOG.error("{} failed", operation, cause);
        return ActionResult.FAILED;
    }

    private static Throwable unwrap(Throwable error) {
        Throwable t = error;
        while (t instanceof CompletionException && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }
}
