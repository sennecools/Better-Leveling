package com.betterleveling.service;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.daily.QuestRef;
import com.betterleveling.core.economy.CoinKeys;
import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.feedback.Feedback;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.service.ActionResult;
import com.betterleveling.core.service.IntegrationStatus;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.core.service.ServicePorts;
import com.betterleveling.core.testkit.FakeChunkPerkPort;
import com.betterleveling.core.testkit.FakeCoinGateway;
import com.betterleveling.core.testkit.InMemoryStorage;
import com.betterleveling.core.testkit.RecordingFeedbackSink;
import com.betterleveling.core.testkit.TestClocks;
import com.betterleveling.cosmetics.ConfiguredCosmeticCatalog;
import com.betterleveling.daily.ConfiguredDailyPlanner;
import com.betterleveling.progression.ConfiguredProgressionRules;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real rules end to end: the ATM10 day of a max-level player progresses from mining, play time, crafts and kills. */
class DailyProgressFlowTest {

    private static final UUID P = UUID.fromString("73c41ac4-3fe3-464b-8458-dfe03a2468b9");
    private static final IntegrationStatus STANDALONE = new IntegrationStatus(false, false, false, false, false);

    private final ServiceFakes.MutableClock clock = new ServiceFakes.MutableClock(TestClocks.NOW);
    private final InMemoryStorage storage = InMemoryStorage.direct(clock);
    private final RecordingFeedbackSink feedback = new RecordingFeedbackSink();
    private final RuleSet rules = rules(List.of(
            new ChallengeTemplate("craft_cogwheel", ChallengeType.CRAFT_ITEM, "create:cogwheel", 16, 1,
                    "Craft 16 Cogwheels"),
            new ChallengeTemplate("active_45", ChallengeType.ACTIVE_TIME, "*", 45, 1, "Play actively for 45 minutes"),
            new ChallengeTemplate("mine_any", ChallengeType.MINE_BLOCK, "*", 512, 1, "Mine 512 blocks"),
            new ChallengeTemplate("kill_any", ChallengeType.KILL_MOB, "*", 40, 1, "Defeat 40 mobs"),
            new ChallengeTemplate("obtain_any", ChallengeType.OBTAIN_ITEM, "*", 64, 1, "Collect 64 items")));
    private long tick = 1;

    private static RuleSet rules(List<ChallengeTemplate> templates) {
        return rules(new DailyConfig("UTC", templates.size() - 1, 1, 1, 0, 0, 0, 0, 0, 7, templates));
    }

    private static RuleSet rules(DailyConfig daily) {
        BetterLevelingConfig d = BetterLevelingConfig.defaults();
        BetterLevelingConfig cfg = new BetterLevelingConfig(1, d.progression(), d.xp(), daily, d.cosmetics(),
                d.presentation(), d.integrations(), d.storage());
        return new RuleSet(cfg, new ConfiguredProgressionRules(cfg), new ConfiguredCosmeticCatalog(cfg.cosmetics()),
                new ConfiguredDailyPlanner(cfg));
    }

    private GameplayService joinedAtMaxLevel() {
        GameplayService service = new GameplayService(storage, Runnable::run, clock, rules,
                new ServicePorts(new FakeCoinGateway(), feedback, new FakeChunkPerkPort(), p -> List.of(), STANDALONE));
        service.start();
        service.accept(new GameplayEvent.PlayerJoined(P, "senne1009"));
        int max = rules.progression().maxLevel();
        assertEquals(ActionResult.SUCCESS, service.adminSetLevel(P, max).join());
        assertEquals(max, service.snapshot(P).orElseThrow().progression().level());
        return service;
    }

    private DailyDay today(GameplayService service) {
        return service.snapshot(P).orElseThrow().today().orElseThrow();
    }

    private static int progress(DailyDay day, String templateId) {
        return day.assignments().stream().filter(a -> a.templateId().equals(templateId))
                .mapToInt(DailyAssignment::progress).findFirst().orElseThrow();
    }

    @Test
    void miningPlaytimeCraftingAndKillsAllProgressTheDay() {
        GameplayService service = joinedAtMaxLevel();
        for (int i = 0; i < 30; i++) {
            service.accept(new GameplayEvent.BlockMined(P, i % 2 == 0 ? "minecraft:stone" : "minecraft:deepslate"));
        }
        service.accept(new GameplayEvent.ActivePlaytime(P, 5));
        service.accept(new GameplayEvent.ActivePlaytime(P, 5));
        service.accept(new GameplayEvent.ItemCrafted(P, "create:cogwheel", 8));
        service.accept(new GameplayEvent.ItemCrafted(P, "minecraft:stick", 4));
        service.accept(new GameplayEvent.MobKilled(P, "minecraft:zombie", true));
        service.accept(new GameplayEvent.MobKilled(P, "minecraft:skeleton", true));
        service.accept(new GameplayEvent.MobKilled(P, "minecraft:cow", false));
        service.tick(tick++);

        DailyDay day = today(service);
        assertEquals(30, progress(day, "mine_any"));
        assertEquals(10, progress(day, "active_45"));
        assertEquals(8, progress(day, "craft_cogwheel"));
        assertEquals(2, progress(day, "kill_any"));
    }

    @Test
    void progressIsPersistedAndAnnouncedForTheMenuAndBossBar() {
        GameplayService service = joinedAtMaxLevel();
        feedback.clear();
        service.accept(new GameplayEvent.BlockMined(P, "minecraft:stone"));
        service.tick(tick++);

        DailyDay announced = feedback.all().stream()
                .filter(Feedback.DailyUpdated.class::isInstance).map(f -> ((Feedback.DailyUpdated) f).day())
                .reduce((a, b) -> b).orElseThrow();
        assertEquals(1, progress(announced, "mine_any"));
        DailyDay stored = storage.transactionBlocking("t", tx -> tx.dailies().find(P, announced.day())).orElseThrow();
        assertEquals(announced, stored);
        assertEquals(announced, today(service));
    }

    @Test
    void completingAChallengePaysOnceEvenAtMaxLevel() {
        GameplayService service = joinedAtMaxLevel();
        for (int i = 0; i < 40; i++) {
            service.accept(new GameplayEvent.MobKilled(P, "minecraft:zombie", true));
        }
        service.tick(tick++);
        DailyAssignment kill = today(service).assignments().stream()
                .filter(a -> a.templateId().equals("kill_any")).findFirst().orElseThrow();
        assertTrue(kill.completed());
        assertTrue(kill.paid());
    }

    private static final IntegrationStatus QUESTS_AND_COINS = new IntegrationStatus(true, false, false, false, true);
    private static final long REROLL_PRICE = 5_000;
    /** Exactly one level 1 template per tier; the fourth only satisfies the generic minimum. */
    private static final List<ChallengeTemplate> ONE_PER_TIER = List.of(
            template("medium_craft", ChallengeType.CRAFT_ITEM, "medium", 1, null),
            template("hard_obtain", ChallengeType.OBTAIN_ITEM, "hard", 1, null),
            template("expert_mine", ChallengeType.MINE_BLOCK, "expert", 1, null),
            template("medium_late", ChallengeType.CRAFT_ITEM, "medium", 90, null));

    private final FakeCoinGateway coins = new FakeCoinGateway();

    private static ChallengeTemplate template(String id, ChallengeType type, String tier, Integer minLevel,
                                              Integer maxLevel) {
        return new ChallengeTemplate(id, type, "*", 4, 1, id, tier, minLevel, maxLevel);
    }

    private static DailyConfig tiered(int freeRerolls, List<ChallengeTemplate> templates) {
        DailyConfig d = DailyConfig.defaults();
        return new DailyConfig("UTC", 3, 1, freeRerolls, REROLL_PRICE, 0, d.challengeCoins(), d.bonusCoins(), 15, 7,
                templates, d.tierRewards());
    }

    private GameplayService joined(RuleSet ruleSet) {
        GameplayService service = new GameplayService(storage, Runnable::run, clock, ruleSet, new ServicePorts(coins,
                feedback, new FakeChunkPerkPort(), p -> List.of(new QuestRef("ABCD", "Quest", 1)), QUESTS_AND_COINS));
        service.start();
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
        return service;
    }

    private void rejoin(GameplayService service) {
        service.accept(new GameplayEvent.PlayerLeft(P));
        service.accept(new GameplayEvent.PlayerJoined(P, "Alex"));
    }

    private void completeEverything(GameplayService service) {
        service.accept(new GameplayEvent.ItemCrafted(P, "minecraft:stick", 4));
        service.accept(new GameplayEvent.ItemObtained(P, "minecraft:coal", 4));
        for (int i = 0; i < 4; i++) {
            service.accept(new GameplayEvent.BlockMined(P, "minecraft:stone"));
        }
        service.accept(new GameplayEvent.QuestCompleted(P, "ABCD", 1));
        service.tick(tick++);
    }

    private List<CoinTransaction> rows(CoinPurpose purpose) {
        return storage.transactionBlocking("t", tx -> tx.coinTransactions().byPlayer(P, purpose));
    }

    private static List<DailyAssignment> regular(DailyDay day) {
        return day.assignments().stream().filter(a -> !a.bonus()).toList();
    }

    private static Set<String> regularIds(DailyDay day) {
        return regular(day).stream().map(DailyAssignment::templateId).collect(Collectors.toSet());
    }

    private void assertTieredPayout(GameplayService service) {
        var xp = service.snapshot(P).orElseThrow().xpToday().orElseThrow();
        assertEquals(300, xp.get(XpSource.DAILY_CHALLENGE).xp());
        assertEquals(3, xp.get(XpSource.DAILY_CHALLENGE).events());
        assertEquals(100, xp.get(XpSource.DAILY_BONUS).xp());
        assertEquals(1, xp.get(XpSource.DAILY_BONUS).events());
        assertEquals(67_500, coins.balance(P));
        Map<String, Long> paid = rows(CoinPurpose.CHALLENGE_REWARD).stream()
                .collect(Collectors.toMap(CoinTransaction::key, CoinTransaction::amount));
        Map<String, Long> expected = today(service).assignments().stream()
                .collect(Collectors.toMap(a -> CoinKeys.challenge(P, TestClocks.TODAY, a.slot()),
                        DailyAssignment::coinReward));
        assertEquals(expected, paid);
    }

    @Test
    void tieredDayPaysXpAndCoinsExactlyOnce() {
        GameplayService service = joined(rules(tiered(1, ONE_PER_TIER)));
        Map<String, List<Long>> rewards = today(service).assignments().stream().collect(Collectors.toMap(
                DailyAssignment::templateId, a -> List.of(a.xpReward(), a.coinReward())));
        assertEquals(Map.of("medium_craft", List.of(50L, 7_500L), "hard_obtain", List.of(90L, 15_000L),
                "expert_mine", List.of(160L, 30_000L), DailyAssignment.QUEST_TEMPLATE_ID, List.of(100L, 15_000L)),
                rewards);

        completeEverything(service);
        assertTrue(today(service).assignments().stream().allMatch(DailyAssignment::paid));
        assertTieredPayout(service);

        completeEverything(service);
        rejoin(service);
        completeEverything(service);
        assertTieredPayout(service);
    }

    @Test
    void assignedDaySurvivesLevelReloadAndRejoinUntilAdminReset() {
        List<ChallengeTemplate> templates = List.of(
                template("low_medium", ChallengeType.CRAFT_ITEM, "medium", 1, 49),
                template("low_hard", ChallengeType.OBTAIN_ITEM, "hard", 1, 49),
                template("low_expert", ChallengeType.MINE_BLOCK, "expert", 1, 49),
                template("high_medium", ChallengeType.CRAFT_ITEM, "medium", 50, null),
                template("high_hard", ChallengeType.OBTAIN_ITEM, "hard", 50, null),
                template("high_expert", ChallengeType.MINE_BLOCK, "expert", 50, null));
        GameplayService service = joined(rules(tiered(1, templates)));
        assertEquals(Set.of("low_medium", "low_hard", "low_expert"), regularIds(today(service)));
        service.accept(new GameplayEvent.ItemCrafted(P, "minecraft:stick", 1));
        service.tick(tick++);
        DailyDay assigned = today(service);
        assertEquals(1, progress(assigned, "low_medium"));

        assertEquals(ActionResult.SUCCESS, service.adminSetLevel(P, 60).join());
        assertEquals(assigned, today(service));
        service.reload(rules(new DailyConfig("UTC", 3, 1, 1, REROLL_PRICE, 0, 1, 1, 15, 7, templates)));
        assertEquals(assigned, today(service));
        rejoin(service);
        assertEquals(assigned, today(service));

        service.reload(rules(tiered(1, templates)));
        assertEquals(ActionResult.SUCCESS, service.adminResetDailies(P).join());
        DailyDay reset = today(service);
        assertEquals(Set.of("high_medium", "high_hard", "high_expert"), regularIds(reset));
        assertEquals(0, reset.rerollsUsed());
        assertTrue(reset.assignments().stream().allMatch(a -> a.progress() == 0 && !a.paid()));
    }

    @Test
    void freeRerollWithoutSameTierCandidateIsNotConsumed() {
        assertRerollUnavailable(1);
    }

    @Test
    void paidRerollWithoutSameTierCandidateIsNotCharged() {
        assertRerollUnavailable(0);
    }

    private void assertRerollUnavailable(int freeRerolls) {
        coins.balance(P, 2 * REROLL_PRICE);
        GameplayService service = joined(rules(tiered(freeRerolls, ONE_PER_TIER)));
        DailyDay before = today(service);
        for (DailyAssignment assignment : regular(before)) {
            assertEquals(ActionResult.NOT_ELIGIBLE, service.rerollDaily(P, assignment.slot()).join());
        }
        assertEquals(before, today(service));
        assertEquals(0, today(service).rerollsUsed());
        assertEquals(before, storage.transactionBlocking("t", tx -> tx.dailies().find(P, before.day())).orElseThrow());
        assertEquals(2 * REROLL_PRICE, coins.balance(P));
        assertTrue(coins.calls().isEmpty());
        assertTrue(rows(CoinPurpose.REROLL_PURCHASE).isEmpty());
    }

    @Test
    void rerollKeepsTheTierAndItsRewardWithoutDuplicates() {
        List<ChallengeTemplate> templates = List.of("medium", "hard", "expert").stream()
                .flatMap(tier -> IntStream.range(0, 4).mapToObj(
                        i -> template(tier + "_" + i, ChallengeType.CRAFT_ITEM, tier, 1, null))).toList();
        DailyConfig daily = tiered(1, templates);
        coins.balance(P, REROLL_PRICE);
        GameplayService service = joined(rules(daily));
        for (int slot = 0; slot < 2; slot++) {
            DailyDay before = today(service);
            DailyAssignment old = before.slot(slot).orElseThrow();
            assertEquals(ActionResult.SUCCESS, service.rerollDaily(P, slot).join());
            DailyAssignment next = today(service).slot(slot).orElseThrow();
            assertFalse(regularIds(before).contains(next.templateId()));
            assertEquals(daily.tierFor(old.templateId()), daily.tierFor(next.templateId()));
            assertEquals(old.xpReward(), next.xpReward());
            assertEquals(old.coinReward(), next.coinReward());
        }
        assertEquals(2, today(service).rerollsUsed());
        assertEquals(0, coins.balance(P));
        assertEquals(1, rows(CoinPurpose.REROLL_PURCHASE).size());
    }
}
