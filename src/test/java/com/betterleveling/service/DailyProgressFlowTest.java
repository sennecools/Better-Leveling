package com.betterleveling.service;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.feedback.Feedback;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        BetterLevelingConfig d = BetterLevelingConfig.defaults();
        DailyConfig daily = new DailyConfig("UTC", templates.size() - 1, 1, 1, 0, 0, 0, 0, 0, 7, templates);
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
}
