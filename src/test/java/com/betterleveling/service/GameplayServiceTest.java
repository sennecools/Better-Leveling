package com.betterleveling.service;

import com.betterleveling.core.config.CosmeticsConfig;
import com.betterleveling.cosmetics.ConfiguredCosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.daily.QuestRef;
import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.economy.CoinKeys;
import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinResult;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.economy.CoinTxStatus;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.feedback.Feedback;
import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.PerkGrantRecord;
import com.betterleveling.core.perk.PerkReport;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.service.ActionResult;
import com.betterleveling.core.service.IntegrationStatus;
import com.betterleveling.core.service.PlayerSnapshot;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.core.service.ServicePorts;
import com.betterleveling.core.storage.Storage;
import com.betterleveling.core.storage.StorageException;
import com.betterleveling.core.storage.StorageState;
import com.betterleveling.core.storage.TxWork;
import com.betterleveling.core.testkit.FakeChunkPerkPort;
import com.betterleveling.core.testkit.FakeCoinGateway;
import com.betterleveling.core.testkit.InMemoryStorage;
import com.betterleveling.core.testkit.RecordingFeedbackSink;
import com.betterleveling.core.testkit.TestClocks;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameplayServiceTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final IntegrationStatus ALL = new IntegrationStatus(true, true, false, false, true);
    private static final IntegrationStatus STANDALONE = new IntegrationStatus(false, false, false, false, false);

    private final ServiceFakes.MutableClock clock = new ServiceFakes.MutableClock(TestClocks.NOW);
    private final InMemoryStorage storage = InMemoryStorage.direct(clock);
    private final FakeCoinGateway coins = new FakeCoinGateway();
    private final RecordingFeedbackSink feedback = new RecordingFeedbackSink();
    private final FakeChunkPerkPort chunks = new FakeChunkPerkPort();
    private final List<QuestRef> frontier = new ArrayList<>();
    private final RuleSet rules = ServiceFakes.rules();
    private long tick = 1;

    private GameplayService start(IntegrationStatus status) {
        return start(status, coins);
    }

    private GameplayService start(IntegrationStatus status, CoinGateway gateway) {
        return start(storage, status, gateway);
    }

    private GameplayService start(Storage backing, IntegrationStatus status, CoinGateway gateway) {
        GameplayService service = new GameplayService(backing, Runnable::run, clock, rules,
                new ServicePorts(gateway, feedback, chunks, p -> List.copyOf(frontier), status));
        service.start();
        return service;
    }

    private GameplayService joined(IntegrationStatus status) {
        GameplayService service = start(status);
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        return service;
    }

    private void tick(GameplayService service) {
        service.tick(tick++);
    }

    private static ActionResult result(CompletableFuture<ActionResult> future) {
        return future.join();
    }

    private record Deferred<T>(TxWork<T> work, CompletableFuture<T> future) {
    }

    /** Holds the first transaction of one operation so a later one can commit before it. */
    private static final class DeferredStorage implements Storage {

        private final Storage delegate;
        private final String held;
        private final List<Deferred<?>> pending = new ArrayList<>();
        private boolean hold = true;

        DeferredStorage(Storage delegate, String held) {
            this.delegate = delegate;
            this.held = held;
        }

        @Override
        public <T> CompletableFuture<T> transaction(String operation, TxWork<T> work) {
            if (hold && held.equals(operation)) {
                hold = false;
                CompletableFuture<T> future = new CompletableFuture<>();
                pending.add(new Deferred<>(work, future));
                return future;
            }
            return delegate.transaction(operation, work);
        }

        void release() {
            for (Deferred<?> deferred : pending) {
                replay(deferred);
            }
            pending.clear();
        }

        @SuppressWarnings("unchecked")
        private <T> void replay(Deferred<?> deferred) {
            Deferred<T> typed = (Deferred<T>) deferred;
            delegate.transaction(held, typed.work()).whenComplete((value, error) -> {
                if (error != null) {
                    typed.future().completeExceptionally(error);
                } else {
                    typed.future().complete(value);
                }
            });
        }

        @Override
        public <T> T transactionBlocking(String operation, TxWork<T> work) {
            return delegate.transactionBlocking(operation, work);
        }

        @Override
        public StorageState state() {
            return delegate.state();
        }

        @Override
        public boolean shutdown(Duration timeout) {
            return delegate.shutdown(timeout);
        }

        @Override
        public void close() {
            delegate.close();
        }
    }

    private PlayerSnapshot snap(GameplayService service) {
        return service.snapshot(P).orElseThrow();
    }

    private DailyDay today(GameplayService service) {
        return snap(service).today().orElseThrow();
    }

    private long ledger(GameplayService service, XpSource source) {
        return snap(service).xpToday().orElseThrow().get(source).xp();
    }

    private List<CoinTransaction> rows(CoinPurpose purpose) {
        return storage.transactionBlocking("t", tx -> tx.coinTransactions().byPlayer(P, purpose));
    }

    private void mine(GameplayService service, int count, String block) {
        for (int i = 0; i < count; i++) {
            service.accept(new GameplayEvent.BlockMined(P, block));
        }
        tick(service);
    }

    @Test
    void joinCreatesPlayerDailiesAndLoginOncePerDay() {
        GameplayService service = joined(ALL);
        PlayerSnapshot s = snap(service);
        assertEquals("Alex", s.progression().lastKnownName());
        assertEquals(20, s.progression().xp());
        assertEquals(4, s.today().orElseThrow().assignments().size());
        assertEquals(List.of(Feedback.XpGained.class, Feedback.DailyUpdated.class, Feedback.PlayerStateChanged.class),
                feedback.all().stream().map(Object::getClass).toList());
        assertEquals(Optional.of(P), service.findPlayer("aLEX"));
        assertEquals(1, service.view(P).orElseThrow().level());

        service.accept(new GameplayEvent.PlayerLeft(P));
        assertTrue(snap(service).today().isEmpty());
        service.accept(new GameplayEvent.PlayerJoined(P, "Alexa"));
        assertEquals(20, snap(service).progression().xp());
        assertEquals(2, snap(service).xpToday().orElseThrow().get(XpSource.LOGIN).events());
        assertEquals(Optional.of(P), service.findPlayer("alexa"));
        assertTrue(service.findPlayer("alex").isEmpty());
    }

    @Test
    void sourceCapLimitsMiningWhileEventsAreCounted() {
        GameplayService service = joined(STANDALONE);
        mine(service, 30, "minecraft:stone");
        assertEquals(60, ledger(service, XpSource.MINING));
        assertEquals(30, snap(service).xpToday().orElseThrow().get(XpSource.MINING).events());
        assertEquals(ServiceFakes.CHALLENGE_XP, ledger(service, XpSource.DAILY_CHALLENGE));
    }

    @Test
    void questPaysOnlyOnceButStillProgressesDailies() {
        frontier.add(new QuestRef("ABCD", "Quest", 1));
        GameplayService service = joined(new IntegrationStatus(true, false, false, false, false));
        assertEquals("ABCD", today(service).slot(3).orElseThrow().target());
        service.accept(new GameplayEvent.QuestCompleted(P, "ABCD", 1));
        service.accept(new GameplayEvent.QuestCompleted(P, "ABCD", 1));
        tick(service);
        assertEquals(50, ledger(service, XpSource.QUEST));
        assertEquals(1, snap(service).xpToday().orElseThrow().get(XpSource.QUEST).events());
        assertTrue(today(service).slot(3).orElseThrow().paid());
        assertEquals(ServiceFakes.BONUS_XP, ledger(service, XpSource.DAILY_BONUS));
    }

    @Test
    void dailyPaysExactlyOnceWithCoins() {
        GameplayService service = joined(ALL);
        mine(service, 3, "minecraft:stone");
        mine(service, 5, "minecraft:stone");
        DailyAssignment slot = today(service).slot(0).orElseThrow();
        assertTrue(slot.paid());
        assertEquals(ServiceFakes.CHALLENGE_XP, ledger(service, XpSource.DAILY_CHALLENGE));
        List<CoinTransaction> rows = rows(CoinPurpose.CHALLENGE_REWARD);
        assertEquals(1, rows.size());
        assertEquals(CoinKeys.challenge(P, TestClocks.TODAY, 0), rows.get(0).key());
        assertEquals(CoinTxStatus.COMPLETED, rows.get(0).status());
        assertEquals(ServiceFakes.CHALLENGE_COINS, coins.balance(P));
        assertEquals(1, feedback.of(Feedback.CoinsGained.class).size());
    }

    @Test
    void onlyFirstCompletedBonusPaysAndLocksTheOthers() {
        frontier.add(new QuestRef("AA", "A", 1));
        frontier.add(new QuestRef("BB", "B", 1));
        frontier.add(new QuestRef("CC", "C", 1));
        GameplayService service = joined(new IntegrationStatus(true, false, false, false, true));
        assertEquals(6, today(service).assignments().size());
        service.accept(new GameplayEvent.QuestCompleted(P, "AA", 1));
        service.accept(new GameplayEvent.QuestCompleted(P, "BB", 1));
        tick(service);
        DailyDay day = today(service);
        assertTrue(day.slot(3).orElseThrow().paid());
        assertEquals(0, day.slot(4).orElseThrow().progress());
        assertEquals(ServiceFakes.BONUS_XP, ledger(service, XpSource.DAILY_BONUS));
        assertEquals(1, rows(CoinPurpose.CHALLENGE_REWARD).size());
        assertEquals(ActionResult.NOT_ELIGIBLE, result(service.rerollDaily(P, 5)));
    }

    @Test
    void dayRolloverGeneratesNewDayWithoutLoginXp() {
        GameplayService service = joined(STANDALONE);
        clock.advance(Duration.ofDays(1));
        feedback.clear();
        service.tick(20);
        assertEquals(TestClocks.TODAY.plusDays(1), today(service).day());
        assertEquals(0, ledger(service, XpSource.LOGIN));
        assertEquals(List.of(Feedback.DailyUpdated.class), feedback.all().stream().map(Object::getClass).toList());
    }

    @Test
    void levelUnlocksReachPlayersPastTheLevelWithoutAnnouncement() {
        result(joined(ALL).adminSetLevel(P, 6));
        GameplayService service = startWith(plate("plate_low", 5), plate("plate_high", 8));
        feedback.clear();
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(List.of("plate_low", "title_two"), ownedIds(service));
        assertEquals(List.of(), announced());

        result(service.adminSetLevel(P, 8));
        assertEquals(List.of("plate_high", "plate_low", "title_two"), ownedIds(service));
        assertEquals(List.of("plate_high"), announced());
    }

    @Test
    void loginLevelUpAnnouncesOnlyTheUnlocksOfTheNewLevel() {
        GameplayService before = joined(ALL);
        result(before.adminSetLevel(P, 5));
        result(before.adminAddXp(P, 90));
        clock.advance(Duration.ofDays(1));
        GameplayService service = startWith(plate("plate_old", 3), plate("plate_current", 5), plate("plate_new", 6));
        feedback.clear();
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));

        Feedback.LevelUp up = feedback.of(Feedback.LevelUp.class).get(0);
        assertEquals(5, up.oldLevel());
        assertEquals(6, up.newLevel());
        assertEquals(List.of("plate_new"), announced());
        assertEquals(List.of("plate_current", "plate_new", "plate_old", "title_two"), ownedIds(service));
    }

    @Test
    void aMilestoneRewardIsNotUnlockedByItsRequiredLevel() {
        GameplayService service = startWith(plate("title_two", 1), plate("plate_start", 1));
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(List.of("plate_start"), ownedIds(service));

        result(service.adminSetLevel(P, 2));
        assertEquals(List.of("plate_start", "title_two"), ownedIds(service));
        assertEquals(List.of("title_two"), announced());
    }

    private GameplayService startWith(CosmeticDefinition... catalog) {
        RuleSet custom = new RuleSet(rules.config(), rules.progression(),
                new ConfiguredCosmeticCatalog(new CosmeticsConfig(List.of(catalog))), rules.dailies());
        GameplayService service = new GameplayService(storage, Runnable::run, clock, custom,
                new ServicePorts(coins, feedback, chunks, p -> List.copyOf(frontier), ALL));
        service.start();
        return service;
    }

    private List<String> announced() {
        return feedback.of(Feedback.CosmeticUnlocked.class).stream()
                .map(Feedback.CosmeticUnlocked::cosmeticId).toList();
    }

    private List<String> ownedIds(GameplayService service) {
        return snap(service).owned().stream().map(OwnedCosmetic::cosmeticId).sorted().toList();
    }

    private static CosmeticDefinition plate(String id, int level) {
        return new CosmeticDefinition(id, CosmeticCategory.NAME_PLATE, id, 0, level, "", List.of(1, 2), "");
    }

    @Test
    void milestoneRewardsOnlyOnceAcrossSetLevelDownAndUp() {
        GameplayService service = joined(ALL);
        feedback.clear();
        assertEquals(ActionResult.SUCCESS, result(service.adminSetLevel(P, 3)));
        Feedback.LevelUp up = feedback.of(Feedback.LevelUp.class).get(0);
        assertEquals(List.of(2, 3), up.milestones().stream().map(m -> m.level()).toList());
        assertEquals(100, up.milestones().stream().mapToLong(m -> m.coins()).sum());
        assertEquals(1, feedback.of(Feedback.CosmeticUnlocked.class).size());
        assertEquals(100, coins.balance(P));
        assertEquals(20, snap(service).progression().totalXp());

        assertEquals(ActionResult.SUCCESS, result(service.adminSetLevel(P, 1)));
        feedback.clear();
        assertEquals(ActionResult.SUCCESS, result(service.adminSetLevel(P, 3)));
        assertEquals(1, feedback.of(Feedback.LevelUp.class).size());
        assertEquals(0, feedback.of(Feedback.LevelUp.class).get(0).milestones().stream()
                .mapToLong(m -> m.coins()).sum());
        assertTrue(feedback.of(Feedback.CosmeticUnlocked.class).isEmpty());
        assertEquals(100, coins.balance(P));
        assertEquals(1, rows(CoinPurpose.MILESTONE_REWARD).size());
        assertEquals(ActionResult.INVALID, result(service.adminSetLevel(P, 11)));
        assertEquals(ActionResult.INVALID, result(service.adminAddXp(P, 0)));
    }

    @Test
    void onlyTheFirstAttemptOfAMilestoneRewardNamesItsLevel() {
        GameplayService service = joined(ALL);
        feedback.clear();
        result(service.adminSetLevel(P, 2));
        assertEquals(OptionalInt.of(2), feedback.of(Feedback.CoinsGained.class).get(0).milestone());

        feedback.clear();
        coins.script(CoinResult.UNAVAILABLE);
        storage.transactionBlocking("t", tx -> tx.coinTransactions().insertIfAbsent(CoinTransaction.pending(
                CoinKeys.milestone(P, 7), P, CoinPurpose.MILESTONE_REWARD, "7", 25, tx.now())));
        service.tick(6000);
        service.tick(12000);
        assertEquals(List.of(OptionalInt.empty()), feedback.of(Feedback.CoinsGained.class).stream()
                .map(Feedback.CoinsGained::milestone).toList());
    }

    @Test
    void feedbackOrderWithinOneCommit() {
        GameplayService service = joined(ALL);
        result(service.adminAddXp(P, 60));
        feedback.clear();
        mine(service, 3, "minecraft:stone");
        assertEquals(List.of(Feedback.XpGained.class, Feedback.XpGained.class, Feedback.XpGained.class,
                        Feedback.XpGained.class, Feedback.ChallengeCompleted.class, Feedback.LevelUp.class,
                        Feedback.CosmeticUnlocked.class, Feedback.DailyUpdated.class,
                        Feedback.PlayerStateChanged.class, Feedback.CoinsGained.class, Feedback.CoinsGained.class),
                feedback.all().stream().map(Object::getClass).toList());
        assertEquals(2, snap(service).progression().level());
    }

    @Test
    void cosmeticPurchaseSuccessAndAlreadyOwned() {
        coins.balance(P, 1000);
        GameplayService service = joined(ALL);
        assertEquals(ActionResult.SUCCESS, result(service.purchaseCosmetic(P, "title_shop")));
        assertEquals(500, coins.balance(P));
        assertTrue(snap(service).owned().stream().anyMatch(o -> o.cosmeticId().equals("title_shop")
                && o.source() == CosmeticSource.PURCHASE));
        assertEquals(CoinTxStatus.COMPLETED, rows(CoinPurpose.COSMETIC_PURCHASE).get(0).status());
        assertEquals(ActionResult.ALREADY_DONE, result(service.purchaseCosmetic(P, "title_shop")));
        assertEquals(ActionResult.NOT_ELIGIBLE, result(service.purchaseCosmetic(P, "title_elite")));
        assertEquals(ActionResult.NOT_ELIGIBLE, result(service.purchaseCosmetic(P, "badge_star")));
        assertEquals(ActionResult.UNKNOWN_TARGET, result(service.purchaseCosmetic(P, "nope")));
        assertEquals(ActionResult.UNKNOWN_PLAYER, result(service.purchaseCosmetic(UUID.randomUUID(), "title_shop")));
        assertEquals(500, coins.balance(P));
    }

    @Test
    void cosmeticPurchaseInsufficientAndUnavailable() {
        GameplayService service = joined(ALL);
        assertEquals(ActionResult.INSUFFICIENT_FUNDS, result(service.purchaseCosmetic(P, "title_shop")));
        assertEquals(CoinTxStatus.FAILED, rows(CoinPurpose.COSMETIC_PURCHASE).get(0).status());
        coins.script(CoinResult.UNAVAILABLE);
        assertEquals(ActionResult.ECONOMY_UNAVAILABLE, result(service.purchaseCosmetic(P, "title_shop")));
        assertFalse(snap(service).owned().stream().anyMatch(o -> o.cosmeticId().equals("title_shop")));
    }

    @Test
    void purchaseRefundsWhenEffectNoLongerApplies() {
        coins.balance(P, 1000);
        GameplayService[] holder = new GameplayService[1];
        CoinGateway racing = new CoinGateway() {
            @Override
            public CompletableFuture<CoinResult> deposit(UUID player, long amount, String reason, String key) {
                return coins.deposit(player, amount, reason, key);
            }

            @Override
            public CompletableFuture<CoinResult> withdraw(UUID player, long amount, String reason, String key) {
                holder[0].adminGrantCosmetic(player, "title_shop").join();
                return coins.withdraw(player, amount, reason, key);
            }

            @Override
            public String format(long amount) {
                return coins.format(amount);
            }
        };
        holder[0] = start(ALL, racing);
        holder[0].accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(ActionResult.ALREADY_DONE, result(holder[0].purchaseCosmetic(P, "title_shop")));
        CoinTransaction purchase = rows(CoinPurpose.COSMETIC_PURCHASE).get(0);
        assertEquals(CoinTxStatus.REFUNDED, purchase.status());
        CoinTransaction refund = rows(CoinPurpose.REFUND).get(0);
        assertEquals(CoinKeys.refund(purchase.key()), refund.key());
        assertEquals(CoinTxStatus.COMPLETED, refund.status());
        assertEquals(1000, coins.balance(P));
    }

    @Test
    void pendingPurchaseOfSameTargetIsInProgress() {
        coins.balance(P, 1000);
        GameplayService service = joined(ALL);
        storage.transactionBlocking("t", tx -> tx.coinTransactions().insertIfAbsent(CoinTransaction.pending(
                CoinKeys.purchase(UUID.randomUUID()), P, CoinPurpose.COSMETIC_PURCHASE, "title_shop", 500,
                tx.now())));
        assertEquals(ActionResult.IN_PROGRESS, result(service.purchaseCosmetic(P, "title_shop")));
        assertEquals(1000, coins.balance(P));
    }

    @Test
    void crashRecoveryReplaysWithdrawWithoutDoubleCharge() {
        coins.balance(P, 1000);
        GameplayService first = joined(ALL);
        String charged = CoinKeys.purchase(UUID.randomUUID());
        String unsent = CoinKeys.purchase(UUID.randomUUID());
        storage.transactionBlocking("t", tx -> {
            tx.coinTransactions().insertIfAbsent(CoinTransaction.pending(charged, P, CoinPurpose.COSMETIC_PURCHASE,
                    "title_shop", 500, tx.now()));
            tx.coinTransactions().insertIfAbsent(CoinTransaction.pending(unsent, P, CoinPurpose.REROLL_PURCHASE,
                    TestClocks.TODAY + ":1", ServiceFakes.REROLL_PRICE, tx.now()));
            tx.dailies().save(tx.dailies().find(P, TestClocks.TODAY).orElseThrow().withRerollsUsed(1));
            return null;
        });
        coins.withdraw(P, 500, "crash", charged).join();
        first.stop();

        GameplayService second = start(ALL);
        assertEquals(500 - ServiceFakes.REROLL_PRICE, coins.balance(P));
        assertEquals(2, coins.calls().stream().filter(c -> c.key().equals(charged)).count());
        assertEquals(CoinTxStatus.COMPLETED, storage.transactionBlocking("t",
                tx -> tx.coinTransactions().find(charged)).orElseThrow().status());
        assertTrue(second.snapshot(P).orElseThrow().owned().stream()
                .map(OwnedCosmetic::cosmeticId).anyMatch("title_shop"::equals));
        DailyDay day = storage.transactionBlocking("t", tx -> tx.dailies().find(P, TestClocks.TODAY)).orElseThrow();
        assertEquals(2, day.rerollsUsed());
        assertEquals("obtain_any", day.slot(1).orElseThrow().templateId());
    }

    @Test
    void recoveryKeepsRowPendingWhenEconomyNotReady() {
        coins.balance(P, 1000);
        joined(ALL).stop();
        String key = CoinKeys.purchase(UUID.randomUUID());
        storage.transactionBlocking("t", tx -> tx.coinTransactions().insertIfAbsent(CoinTransaction.pending(key, P,
                CoinPurpose.COSMETIC_PURCHASE, "title_shop", 500, tx.now())));
        coins.script(CoinResult.UNAVAILABLE);
        start(ALL);
        CoinTransaction row = storage.transactionBlocking("t", tx -> tx.coinTransactions().find(key)).orElseThrow();
        assertEquals(CoinTxStatus.PENDING, row.status());
        assertEquals(1, row.attempts());
    }

    @Test
    void rerollLimitsPriceAndValidation() {
        coins.balance(P, 1000);
        GameplayService service = joined(ALL);
        mine(service, 3, "minecraft:stone");
        assertEquals(ActionResult.NOT_ELIGIBLE, result(service.rerollDaily(P, 0)));
        assertEquals(ActionResult.INVALID, result(service.rerollDaily(P, 99)));
        assertEquals(ActionResult.SUCCESS, result(service.rerollDaily(P, 3)));
        DailyDay day = today(service);
        assertEquals(1, day.rerollsUsed());
        assertTrue(day.slot(3).orElseThrow().bonus());
        assertEquals("obtain_any", day.slot(3).orElseThrow().templateId());
        assertEquals(1000 + ServiceFakes.CHALLENGE_COINS, coins.balance(P));
        assertTrue(rows(CoinPurpose.REROLL_PURCHASE).isEmpty());
        assertEquals(ActionResult.SUCCESS, result(service.rerollDaily(P, 1)));
        day = today(service);
        assertEquals(2, day.rerollsUsed());
        assertEquals("obtain_any", day.slot(1).orElseThrow().templateId());
        assertEquals(1000 + ServiceFakes.CHALLENGE_COINS - ServiceFakes.REROLL_PRICE, coins.balance(P));
        assertEquals(CoinTxStatus.COMPLETED, rows(CoinPurpose.REROLL_PURCHASE).get(0).status());
        assertEquals(ActionResult.LIMIT_REACHED, result(service.rerollDaily(P, 2)));
        assertEquals(ActionResult.ALREADY_DONE, result(service.purchaseBonusChallenge(P)));
        service.accept(new GameplayEvent.PlayerLeft(P));
        assertEquals(ActionResult.NOT_ELIGIBLE, result(service.rerollDaily(P, 2)));
        assertEquals(ActionResult.NOT_ELIGIBLE, result(service.purchaseBonusChallenge(P)));
    }

    @Test
    void staleFreeRerollRequestIsRejected() {
        DeferredStorage gated = new DeferredStorage(storage, "reroll");
        GameplayService service = start(gated, ALL, coins);
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        CompletableFuture<ActionResult> first = service.rerollDaily(P, 1);
        assertEquals(ActionResult.SUCCESS, result(service.rerollDaily(P, 2)));
        gated.release();
        assertEquals(ActionResult.NOT_ELIGIBLE, result(first));
        DailyDay day = today(service);
        assertEquals(1, day.rerollsUsed());
        assertEquals("kill_any", day.slot(1).orElseThrow().templateId());
        assertEquals("obtain_any", day.slot(2).orElseThrow().templateId());
    }

    @Test
    void loginStreakCountsConsecutiveDays() {
        GameplayService service = joined(STANDALONE);
        assertEquals(1, snap(service).loginStreak());
        service.accept(new GameplayEvent.PlayerLeft(P));
        clock.advance(Duration.ofDays(1));
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(2, snap(service).loginStreak());
        service.accept(new GameplayEvent.PlayerLeft(P));
        clock.advance(Duration.ofDays(2));
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(1, snap(service).loginStreak());
    }

    @Test
    void standaloneIsFreeAndWritesNoCoinRows() {
        GameplayService service = joined(STANDALONE);
        assertEquals(ActionResult.ECONOMY_UNAVAILABLE, result(service.purchaseCosmetic(P, "title_shop")));
        assertEquals(ActionResult.SUCCESS, result(service.rerollDaily(P, 1)));
        mine(service, 3, "minecraft:stone");
        result(service.adminSetLevel(P, 3));
        assertTrue(storage.transactionBlocking("t", tx -> tx.coinTransactions().pending()).isEmpty());
        assertTrue(rows(CoinPurpose.CHALLENGE_REWARD).isEmpty());
        assertTrue(rows(CoinPurpose.MILESTONE_REWARD).isEmpty());
        assertTrue(coins.calls().isEmpty());
    }

    @Test
    void equipUnequipToggleAndAdminGrant() {
        GameplayService service = joined(STANDALONE);
        assertEquals(ActionResult.UNKNOWN_TARGET, result(service.equip(P, "nope")));
        assertEquals(ActionResult.NOT_ELIGIBLE, result(service.equip(P, "badge_star")));
        assertEquals(ActionResult.UNKNOWN_TARGET, result(service.adminGrantCosmetic(P, "nope")));
        assertEquals(ActionResult.SUCCESS, result(service.adminGrantCosmetic(P, "badge_star")));
        assertEquals(ActionResult.ALREADY_DONE, result(service.adminGrantCosmetic(P, "badge_star")));
        feedback.clear();
        assertEquals(ActionResult.SUCCESS, result(service.equip(P, "badge_star")));
        assertEquals(Optional.of("S"), service.view(P).orElseThrow().badge());
        assertEquals(1, feedback.of(Feedback.PlayerStateChanged.class).size());
        assertEquals(ActionResult.ALREADY_DONE, result(service.equip(P, "badge_star")));
        assertEquals(ActionResult.SUCCESS, result(service.unequip(P, CosmeticCategory.BADGE)));
        assertEquals(ActionResult.ALREADY_DONE, result(service.unequip(P, CosmeticCategory.BADGE)));
        assertEquals(ActionResult.SUCCESS, result(service.setToggle(P, CosmeticToggle.XP_ACTIONBAR, false)));
        assertEquals(ActionResult.ALREADY_DONE, result(service.setToggle(P, CosmeticToggle.XP_ACTIONBAR, false)));
        assertFalse(snap(service).loadout().enabled(CosmeticToggle.XP_ACTIONBAR));
    }

    @Test
    void adminResetDailiesRegeneratesAnUnpaidDay() {
        GameplayService service = joined(ALL);
        mine(service, 2, "minecraft:stone");
        assertEquals(ActionResult.SUCCESS, result(service.rerollDaily(P, 1)));
        assertEquals(2, today(service).slot(0).orElseThrow().progress());
        assertEquals(ActionResult.SUCCESS, result(service.adminResetDailies(P)));
        DailyDay reset = today(service);
        assertEquals(0, reset.slot(0).orElseThrow().progress());
        assertEquals("kill_any", reset.slot(1).orElseThrow().templateId());
        assertEquals(0, reset.rerollsUsed());
        assertEquals(reset, storedDay());
        mine(service, 3, "minecraft:stone");
        assertChallengePaidOnce(service);
    }

    @Test
    void adminResetDailiesRejectsAPaidChallenge() {
        GameplayService service = joined(ALL);
        mine(service, 3, "minecraft:stone");
        DailyDay paid = today(service);
        assertEquals(ActionResult.ALREADY_DONE, result(service.adminResetDailies(P)));
        assertEquals(paid, today(service));
        assertEquals(paid, storedDay());
        mine(service, 3, "minecraft:stone");
        assertChallengePaidOnce(service);

        service.accept(new GameplayEvent.PlayerLeft(P));
        assertEquals(ActionResult.ALREADY_DONE, result(service.adminResetDailies(P)));
        assertEquals(paid, storedDay());
    }

    @Test
    void adminResetDailiesRejectsAPaidBonusSoNoOtherBonusCanPay() {
        frontier.add(new QuestRef("AA", "A", 1));
        frontier.add(new QuestRef("BB", "B", 1));
        GameplayService service = joined(new IntegrationStatus(true, false, false, false, true));
        service.accept(new GameplayEvent.QuestCompleted(P, "AA", 1));
        tick(service);
        DailyDay paid = today(service);
        assertTrue(paid.slot(3).orElseThrow().paid());
        assertEquals(ActionResult.ALREADY_DONE, result(service.adminResetDailies(P)));
        assertEquals(paid, today(service));
        service.accept(new GameplayEvent.QuestCompleted(P, "BB", 1));
        tick(service);
        assertEquals(ServiceFakes.BONUS_XP, ledger(service, XpSource.DAILY_BONUS));
        assertEquals(List.of(CoinKeys.challenge(P, TestClocks.TODAY, 3)), challengeKeys());
    }

    @Test
    void adminResetDailiesDoesNotRepeatTheLoginReward() {
        GameplayService service = joined(ALL);
        assertEquals(20, ledger(service, XpSource.LOGIN));
        assertEquals(ActionResult.SUCCESS, result(service.adminResetDailies(P)));
        assertEquals(1, snap(service).xpToday().orElseThrow().get(XpSource.LOGIN).events());
        service.accept(new GameplayEvent.PlayerLeft(P));
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(20, ledger(service, XpSource.LOGIN));
        assertEquals(20, snap(service).progression().xp());
        assertEquals(1, snap(service).loginStreak());
    }

    @Test
    void adminResetQueuedBehindACompletionIsRejected() {
        DeferredStorage gated = new DeferredStorage(storage, "admin-dailies");
        GameplayService service = start(gated, ALL, coins);
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        CompletableFuture<ActionResult> reset = service.adminResetDailies(P);
        mine(service, 3, "minecraft:stone");
        DailyDay paid = today(service);
        assertFalse(reset.isDone());
        gated.release();
        assertEquals(ActionResult.ALREADY_DONE, result(reset));
        assertEquals(paid, today(service));
        assertEquals(paid, storedDay());
        assertChallengePaidOnce(service);
    }

    @Test
    void completionQueuedBehindAnAdminResetPaysOnceOnTheNewDay() {
        DeferredStorage gated = new DeferredStorage(storage, "events");
        GameplayService service = start(gated, ALL, coins);
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        mine(service, 3, "minecraft:stone");
        assertEquals(0, today(service).slot(0).orElseThrow().progress());
        assertEquals(ActionResult.SUCCESS, result(service.adminResetDailies(P)));
        gated.release();
        assertChallengePaidOnce(service);
        assertEquals(ActionResult.ALREADY_DONE, result(service.adminResetDailies(P)));
        mine(service, 3, "minecraft:stone");
        assertChallengePaidOnce(service);
    }

    private DailyDay storedDay() {
        return storage.transactionBlocking("t", tx -> tx.dailies().find(P, TestClocks.TODAY)).orElseThrow();
    }

    private List<String> challengeKeys() {
        return rows(CoinPurpose.CHALLENGE_REWARD).stream().map(CoinTransaction::key).toList();
    }

    private void assertChallengePaidOnce(GameplayService service) {
        String key = CoinKeys.challenge(P, TestClocks.TODAY, 0);
        assertTrue(today(service).slot(0).orElseThrow().paid());
        assertEquals(ServiceFakes.CHALLENGE_XP, ledger(service, XpSource.DAILY_CHALLENGE));
        assertEquals(1, snap(service).xpToday().orElseThrow().get(XpSource.DAILY_CHALLENGE).events());
        assertEquals(List.of(key), challengeKeys());
        assertEquals(1, coins.calls().stream().filter(c -> c.key().equals(key)).count());
    }

    @Test
    void perkFirstContactAdoptsExtrasAndDriftIsPreserved() {
        chunks.set(P, new ChunkExtras(5, 1));
        GameplayService service = joined(new IntegrationStatus(false, true, false, false, false));
        PerkGrantRecord grant = storage.transactionBlocking("t", tx -> tx.perkGrants().find(P)).orElseThrow();
        assertEquals(new ChunkExtras(5, 1), grant.adminExtras());

        result(service.adminSetLevel(P, 2));
        assertEquals(new ChunkExtras(7, 1), chunks.read(P).orElseThrow());

        chunks.set(P, new ChunkExtras(10, 1));
        assertEquals(PerkReport.Status.DRIFT, service.auditPerks(P).join().status());
        PerkReport report = service.reconcilePerks(P).join();
        assertEquals(PerkReport.Status.IN_SYNC, report.status());
        assertEquals(new ChunkExtras(8, 1), report.adminExtras());

        result(service.adminSetLevel(P, 3));
        assertEquals(new ChunkExtras(11, 1), chunks.read(P).orElseThrow());

        chunks.failWrites(true);
        result(service.adminSetLevel(P, 1));
        PerkReport failed = service.reconcilePerks(P).join();
        assertEquals(PerkReport.Status.FAILED, failed.status());
        assertEquals(new ChunkExtras(11, 1), storage.transactionBlocking("t", tx -> tx.perkGrants().find(P))
                .orElseThrow().written());
    }

    @Test
    void perksUnavailableWithoutIntegrationAndNoDataWithoutTeam() {
        GameplayService service = joined(STANDALONE);
        assertEquals(PerkReport.Status.UNAVAILABLE, service.reconcilePerks(P).join().status());
        GameplayService chunked = new GameplayService(storage, Runnable::run, clock, rules,
                new ServicePorts(coins, feedback, chunks, p -> List.of(),
                        new IntegrationStatus(false, true, false, false, false)));
        chunked.start();
        assertEquals(PerkReport.Status.NO_DATA, chunked.reconcilePerks(P).join().status());
    }

    @Test
    void storageFailuresAreValuesAndStopDisablesEverything() {
        GameplayService service = joined(STANDALONE);
        storage.failNextTransaction(StorageException.Kind.BUSY);
        assertEquals(ActionResult.BUSY, result(service.adminAddXp(P, 5)));
        storage.failNextTransaction(StorageException.Kind.FAILED);
        assertEquals(ActionResult.FAILED, result(service.adminAddXp(P, 5)));

        service.stop();
        feedback.clear();
        assertEquals(ActionResult.UNAVAILABLE, result(service.adminAddXp(P, 5)));
        service.accept(new GameplayEvent.BlockMined(P, "minecraft:stone"));
        tick(service);
        assertTrue(feedback.all().isEmpty());
        assertEquals(20, service.snapshot(P).orElseThrow().progression().xp());
    }

    @Test
    void cacheReloadsAllPlayersAtStartAndApiViewReadsIt() {
        joined(STANDALONE).stop();
        GameplayService fresh = start(STANDALONE);
        assertEquals("[*1]", fresh.view(P).orElseThrow().formattedStar());
        assertTrue(fresh.snapshot(P).orElseThrow().today().isEmpty());
        assertEquals(LocalDate.of(2026, 12, 15), TestClocks.TODAY);
    }

    @Test
    void questCompletedBeforeJoinInSameTickIsPaidOnJoin() {
        frontier.add(new QuestRef("ABCD", "Quest", 1));
        GameplayService service = start(new IntegrationStatus(true, false, false, false, false));
        service.accept(new GameplayEvent.QuestCompleted(P, "ABCD", 1));
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(50, ledger(service, XpSource.QUEST));
        assertTrue(today(service).slot(3).orElseThrow().paid());
        assertEquals(ServiceFakes.BONUS_XP, ledger(service, XpSource.DAILY_BONUS));
        tick(service);
        assertEquals(50, ledger(service, XpSource.QUEST));
    }

    @Test
    void earlyQuestEventExpiresAtNextTickWithoutJoin() {
        GameplayService service = start(STANDALONE);
        service.accept(new GameplayEvent.QuestCompleted(P, "ABCD", 1));
        tick(service);
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        assertEquals(0, ledger(service, XpSource.QUEST));
        boolean paid = storage.transactionBlocking("t", tx -> tx.questPayouts().exists(P, "ABCD"));
        assertFalse(paid);
    }

    @Test
    void stopFlushesBufferedEventsBeforeDisabling() {
        GameplayService service = joined(STANDALONE);
        feedback.clear();
        service.accept(new GameplayEvent.BlockMined(P, "minecraft:stone"));
        service.accept(new GameplayEvent.BlockMined(P, "minecraft:stone"));
        service.stop();
        long xp = storage.transactionBlocking("t", tx -> tx.progression().find(P)).orElseThrow().xp();
        assertEquals(30, xp);
        assertEquals(10, storage.transactionBlocking("t", tx -> tx.xpLedger().totals(P, TestClocks.TODAY))
                .get(XpSource.MINING).xp());
        assertTrue(feedback.all().isEmpty());
        assertEquals(ActionResult.UNAVAILABLE, result(service.adminAddXp(P, 5)));
    }

    @Test
    void stopWithDeferredCallbacksPersistsQueuedWorkWithoutFeedback() {
        java.util.ArrayDeque<Runnable> callbacks = new java.util.ArrayDeque<>();
        InMemoryStorage async = new InMemoryStorage(callbacks::add, clock);
        GameplayService service = new GameplayService(async, Runnable::run, clock, rules,
                new ServicePorts(coins, feedback, chunks, p -> List.of(), ALL));
        service.start();
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        drain(callbacks);
        feedback.clear();
        for (int i = 0; i < 3; i++) {
            service.accept(new GameplayEvent.BlockMined(P, "minecraft:stone"));
        }
        service.stop();
        drain(callbacks);
        DailyDay day = async.transactionBlocking("t", tx -> tx.dailies().find(P, TestClocks.TODAY)).orElseThrow();
        assertTrue(day.slot(0).orElseThrow().paid());
        assertEquals(CoinTxStatus.PENDING, async.transactionBlocking("t", tx -> tx.coinTransactions()
                .find(CoinKeys.challenge(P, TestClocks.TODAY, 0))).orElseThrow().status());
        assertTrue(feedback.all().isEmpty());
        assertTrue(coins.calls().isEmpty());
    }

    private static void drain(java.util.ArrayDeque<Runnable> callbacks) {
        while (!callbacks.isEmpty()) {
            callbacks.poll().run();
        }
    }
}
