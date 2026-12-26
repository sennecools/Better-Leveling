package com.betterleveling.core.config;

import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.progression.XpSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BetterLevelingConfigTest {

    @Test
    void defaultsAreValidAndMatchTheSpec() {
        BetterLevelingConfig cfg = BetterLevelingConfig.defaults();
        assertEquals(100, cfg.progression().maxLevel());
        assertEquals(11, cfg.progression().starTiers().size());
        assertEquals(650, cfg.xp().globalDailyCap());
        assertEquals(120, cfg.xp().dailyCap(XpSource.ACTIVE_TIME));
        assertEquals(160, cfg.xp().dailyCap(XpSource.QUEST));
        assertEquals(300, cfg.xp().dailyCap(XpSource.DAILY_CHALLENGE));
        assertEquals(100, cfg.xp().dailyCap(XpSource.DAILY_BONUS));
        assertEquals(60, cfg.xp().dailyCap(XpSource.MINING));
        assertEquals(60, cfg.xp().dailyCap(XpSource.COMBAT));
        assertEquals(100, cfg.xp().dailyCap(XpSource.COBBLEMON));
        assertEquals(Long.MAX_VALUE, cfg.xp().dailyCap(XpSource.ADMIN));
        assertEquals(35, cfg.xp().dailyChallengeXp());
        assertEquals(100, cfg.xp().dailyBonusXp());
        assertEquals(List.of(2L, 5L, 10L, 15L, 25L), cfg.xp().quests().tierXp());
        assertEquals(0, cfg.daily().challengeCoins());
        assertEquals(15_000, cfg.daily().bonusCoins());
        assertEquals(Map.of("medium", new DailyConfig.Reward(50, 7_500), "hard", new DailyConfig.Reward(90, 15_000),
                "expert", new DailyConfig.Reward(160, 30_000)), cfg.daily().tierRewards());
        assertEquals(3, cfg.daily().picksPerDay());
        assertEquals(1, cfg.daily().rerollsPerDay());
        assertEquals(1, cfg.daily().freeRerollsPerDay());
        assertEquals(2, cfg.daily().totalRerollsPerDay());
        assertEquals(5_000, cfg.daily().rerollPrice());
        assertTrue(cfg.daily().templates().stream().noneMatch(t -> t.type() == ChallengeType.COMPLETE_QUEST));
        assertEquals(20, cfg.progression().milestones().size());
    }

    @Test
    void milestoneMustReferenceKnownCosmetic() {
        BetterLevelingConfig d = BetterLevelingConfig.defaults();
        ProgressionConfig p = d.progression();
        ProgressionConfig broken = new ProgressionConfig(p.maxLevel(), p.curveBase(), p.curveLinear(),
                p.curveQuadraticPermille(), p.levelsPerStar(), p.starTiers(),
                List.of(new LevelMilestone(5, 0, List.of("nope"), 0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> new BetterLevelingConfig(1, broken, d.xp(), d.daily(),
                d.cosmetics(), d.presentation(), d.integrations(), d.storage()));
    }

    @Test
    void xpConfigRequiresEveryCappedSource() {
        XpConfig x = XpConfig.defaults();
        assertThrows(IllegalArgumentException.class, () -> new XpConfig(400, Map.of(XpSource.LOGIN, 20L), 20,
                x.activeTime(), x.quests(), 35, 60, x.mining(), x.combat(), x.cobblemon()));
    }

    @Test
    void cosmeticFieldsAreCheckedPerCategory() {
        assertThrows(IllegalArgumentException.class, () -> new CosmeticDefinition("t", CosmeticCategory.TITLE, "T",
                0, 1, "", List.of(0xFFFFFF), ""));
        assertThrows(IllegalArgumentException.class, () -> new CosmeticDefinition("t", CosmeticCategory.TRAIL, "T",
                0, 1, "", List.of(), "flame"));
        assertThrows(IllegalArgumentException.class, () -> new CosmeticDefinition("j",
                CosmeticCategory.JOIN_MESSAGE, "J", 0, 1, "hello", List.of(), ""));
    }

    @Test
    void templateTargetsAreCheckedPerType() {
        assertThrows(IllegalArgumentException.class,
                () -> new ChallengeTemplate("a", ChallengeType.ACTIVE_TIME, "minecraft:stone", 1, 1, "x"));
        assertThrows(IllegalArgumentException.class,
                () -> new ChallengeTemplate("q", ChallengeType.COMPLETE_QUEST, "*", 1, 1, "x"));
        new ChallengeTemplate("c", ChallengeType.CATCH_TYPE, "fire", 1, 1, "x");
    }

    @Test
    void omittedTierAndLevelsAreCanonicalized() {
        ChallengeTemplate omitted = new ChallengeTemplate("a", ChallengeType.MINE_BLOCK, "*", 1, 1, "x");
        assertEquals(new ChallengeTemplate("a", ChallengeType.MINE_BLOCK, "*", 1, 1, "x", "medium", 1,
                Integer.MAX_VALUE), omitted);
        assertTrue(omitted.eligibleAt(1));
        assertTrue(omitted.eligibleAt(Integer.MAX_VALUE));
    }

    @Test
    void levelBandIsInclusive() {
        ChallengeTemplate banded = template("hard", 10, 20);
        assertFalse(banded.eligibleAt(9));
        assertTrue(banded.eligibleAt(10));
        assertTrue(banded.eligibleAt(20));
        assertFalse(banded.eligibleAt(21));
        assertTrue(template("hard", 5, 5).eligibleAt(5));
    }

    @Test
    void invalidTiersAndBandsAreRejected() {
        for (String tier : List.of("", "easy", "Hard", " hard")) {
            assertThrows(IllegalArgumentException.class, () -> template(tier, 1, 10), tier);
        }
        assertThrows(IllegalArgumentException.class, () -> template("hard", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> template("hard", 11, 10));
        assertThrows(IllegalArgumentException.class, () -> template("hard", null, 0));
    }

    @Test
    void targetListsAreStrippedAndChecked() {
        for (ChallengeType type : List.of(ChallengeType.CRAFT_ITEM, ChallengeType.OBTAIN_ITEM,
                ChallengeType.MINE_BLOCK, ChallengeType.KILL_MOB)) {
            assertEquals("minecraft:stone,#c:ores/iron,create:cogwheel",
                    target(type, " minecraft:stone , #c:ores/iron,create:cogwheel ").target());
            assertEquals("#minecraft:logs", target(type, "#minecraft:logs").target());
            assertEquals("*", target(type, " * ").target());
            for (String bad : List.of("", "stone", "#", "#*", "*,minecraft:stone", "minecraft:stone,*",
                    "minecraft:stone,", "minecraft:stone,,minecraft:dirt", "minecraft:stone minecraft:dirt")) {
                assertThrows(IllegalArgumentException.class, () -> target(type, bad), type + " " + bad);
            }
        }
        assertThrows(IllegalArgumentException.class,
                () -> target(ChallengeType.CATCH_POKEMON, "cobblemon:eevee,cobblemon:pichu"));
        assertThrows(IllegalArgumentException.class, () -> target(ChallengeType.CATCH_POKEMON, "#cobblemon:starters"));
        assertThrows(IllegalArgumentException.class, () -> target(ChallengeType.CATCH_TYPE, "fire,water"));
    }

    @Test
    void tierRewardsAreOptionalAndChecked() {
        DailyConfig d = BetterLevelingConfig.defaults().daily();
        assertEquals(Map.of(), new DailyConfig("UTC", 3, 1, 1, 0, 0, 5, 0, 0, 7, d.templates()).tierRewards());
        assertEquals(Map.of(), withRewards(d.templates(), null).tierRewards());
        Map<String, DailyConfig.Reward> hardOnly = Map.of("hard", new DailyConfig.Reward(90, 0));
        assertEquals(hardOnly, withRewards(d.templates(), hardOnly).tierRewards());
        for (String tier : List.of("easy", "HARD")) {
            assertThrows(IllegalArgumentException.class,
                    () -> withRewards(d.templates(), Map.of(tier, new DailyConfig.Reward(1, 1))), tier);
        }
        assertThrows(IllegalArgumentException.class, () -> new DailyConfig.Reward(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> new DailyConfig.Reward(0, -1));
    }

    @Test
    void tierForDefaultsToMedium() {
        List<ChallengeTemplate> templates = new ArrayList<>(DailyConfig.defaults().templates());
        templates.add(template("expert", 1, 10));
        DailyConfig daily = withRewards(templates, Map.of());
        assertEquals("expert", daily.tierFor("banded"));
        assertEquals("medium", daily.tierFor("mine_any"));
        assertEquals("medium", daily.tierFor("quest"));
    }

    private static ChallengeTemplate template(String tier, Integer minLevel, Integer maxLevel) {
        return new ChallengeTemplate("banded", ChallengeType.MINE_BLOCK, "*", 1, 1, "x", tier, minLevel, maxLevel);
    }

    private static ChallengeTemplate target(ChallengeType type, String target) {
        return new ChallengeTemplate("t", type, target, 1, 1, "x");
    }

    private static DailyConfig withRewards(List<ChallengeTemplate> templates,
                                           Map<String, DailyConfig.Reward> rewards) {
        return new DailyConfig("UTC", 3, 1, 1, 0, 0, 0, 0, 0, 7, templates, rewards);
    }
}
