package com.betterleveling.core.config;

import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.progression.XpSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BetterLevelingConfigTest {

    @Test
    void defaultsAreValidAndMatchTheSpec() {
        BetterLevelingConfig cfg = BetterLevelingConfig.defaults();
        assertEquals(100, cfg.progression().maxLevel());
        assertEquals(11, cfg.progression().starTiers().size());
        assertEquals(400, cfg.xp().globalDailyCap());
        assertEquals(120, cfg.xp().dailyCap(XpSource.ACTIVE_TIME));
        assertEquals(160, cfg.xp().dailyCap(XpSource.QUEST));
        assertEquals(105, cfg.xp().dailyCap(XpSource.DAILY_CHALLENGE));
        assertEquals(60, cfg.xp().dailyCap(XpSource.DAILY_BONUS));
        assertEquals(60, cfg.xp().dailyCap(XpSource.MINING));
        assertEquals(60, cfg.xp().dailyCap(XpSource.COMBAT));
        assertEquals(100, cfg.xp().dailyCap(XpSource.COBBLEMON));
        assertEquals(Long.MAX_VALUE, cfg.xp().dailyCap(XpSource.ADMIN));
        assertEquals(List.of(2L, 5L, 10L, 15L, 25L), cfg.xp().quests().tierXp());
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
}
