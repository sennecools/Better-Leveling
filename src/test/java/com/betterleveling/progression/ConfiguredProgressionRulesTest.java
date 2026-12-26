package com.betterleveling.progression;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.config.ProgressionConfig;
import com.betterleveling.core.event.BattleKind;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.LevelProgress;
import com.betterleveling.core.progression.XpClaim;
import com.betterleveling.core.progression.XpDecision;
import com.betterleveling.core.progression.XpDecision.Limit;
import com.betterleveling.core.progression.XpSource;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfiguredProgressionRulesTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 15);

    private final ConfiguredProgressionRules rules = new ConfiguredProgressionRules(BetterLevelingConfig.defaults());

    private static DailyXpTotals totals() {
        return DailyXpTotals.empty(DAY);
    }

    @Test
    void curveMatchesFormula() {
        assertEquals(112, rules.xpForNextLevel(1));
        assertEquals(255, rules.xpForNextLevel(10));
        assertEquals(4718, rules.xpForNextLevel(99));
        for (int level = 1; level < 100; level++) {
            assertEquals(100 + 12L * level + 35L * level * level / 100, rules.xpForNextLevel(level));
        }
        assertEquals(0, rules.xpForNextLevel(100));
        assertEquals(0, rules.xpForNextLevel(101));
        assertEquals(100, rules.maxLevel());
    }

    @Test
    void levelsContinueAfterTheLastRewardAndStar() {
        BetterLevelingConfig d = BetterLevelingConfig.defaults();
        ProgressionConfig p = d.progression();
        ProgressionConfig endless = new ProgressionConfig(10_000, 100, 5, 88, p.levelsPerStar(), p.starTiers(),
                p.milestones());
        ConfiguredProgressionRules open = new ConfiguredProgressionRules(new BetterLevelingConfig(d.configVersion(),
                endless, d.xp(), d.daily(), d.cosmetics(), d.presentation(), d.integrations(), d.storage()));
        long toHundred = 0;
        for (int level = 1; level < 100; level++) {
            toHundred += open.xpForNextLevel(level);
        }
        assertEquals(63_497, toHundred);
        assertEquals(new LevelProgress(100, 0), open.addXp(1, 0, toHundred));
        assertEquals(new LevelProgress(101, 7), open.addXp(100, 0, open.xpForNextLevel(100) + 7));
        assertEquals(XpDecision.Limit.NONE, open.decide(new XpClaim(XpSource.LOGIN, 20), 250, totals()).limit());
        assertEquals(10, open.star(250));
        assertEquals("[" + open.starTier(10).icon() + "250]", open.formattedStar(250));
        assertEquals(List.of(), open.milestonesBetween(100, open.maxLevel()));
        assertEquals(open.perkTargets(100), open.perkTargets(250));
    }

    @Test
    void starTiersMayEndEarlyButNotExceedTheLevels() {
        ProgressionConfig p = BetterLevelingConfig.defaults().progression();
        assertThrows(IllegalArgumentException.class, () -> new ProgressionConfig(100, 100, 5, 88, 10, List.of(),
                p.milestones()));
        assertThrows(IllegalArgumentException.class, () -> new ProgressionConfig(100, 100, 5, 88, 20, p.starTiers(),
                p.milestones()));
    }

    @Test
    void starsAndFormatting() {
        assertEquals(0, rules.star(1));
        assertEquals(0, rules.star(9));
        assertEquals(1, rules.star(10));
        assertEquals(1, rules.star(19));
        assertEquals(9, rules.star(99));
        assertEquals(10, rules.star(100));
        assertEquals("★", rules.starTier(2).icon());
        assertEquals("[★25]", rules.formattedStar(25));
        assertEquals("[✧1]", rules.formattedStar(1));
        assertThrows(IllegalArgumentException.class, () -> rules.starTier(11));
    }

    @Test
    void claimsPerEvent() {
        assertEquals(Optional.of(new XpClaim(XpSource.LOGIN, 20)), rules.claimFor(new GameplayEvent.PlayerJoined(P, "a")));
        assertEquals(Optional.of(new XpClaim(XpSource.ACTIVE_TIME, 5)),
                rules.claimFor(new GameplayEvent.ActivePlaytime(P, 5)));
        assertEquals(Optional.of(new XpClaim(XpSource.ACTIVE_TIME, 10)),
                rules.claimFor(new GameplayEvent.ActivePlaytime(P, 12)));
        assertEquals(Optional.empty(), rules.claimFor(new GameplayEvent.ActivePlaytime(P, 4)));
        assertEquals(Optional.of(new XpClaim(XpSource.MINING, 8)),
                rules.claimFor(new GameplayEvent.BlockMined(P, "minecraft:deepslate_diamond_ore")));
        assertEquals(Optional.empty(), rules.claimFor(new GameplayEvent.BlockMined(P, "minecraft:stone")));
        assertEquals(Optional.of(new XpClaim(XpSource.COMBAT, 2)),
                rules.claimFor(new GameplayEvent.MobKilled(P, "minecraft:zombie", true)));
        assertEquals(Optional.of(new XpClaim(XpSource.COMBAT, 20)),
                rules.claimFor(new GameplayEvent.MobKilled(P, "minecraft:warden", true)));
        assertEquals(Optional.empty(), rules.claimFor(new GameplayEvent.MobKilled(P, "minecraft:cow", false)));
        assertEquals(Optional.of(new XpClaim(XpSource.QUEST, 2)),
                rules.claimFor(new GameplayEvent.QuestCompleted(P, "1A", 1)));
        assertEquals(Optional.of(new XpClaim(XpSource.QUEST, 25)),
                rules.claimFor(new GameplayEvent.QuestCompleted(P, "1A", 9)));
        assertEquals(Optional.of(new XpClaim(XpSource.COBBLEMON, 4)),
                rules.claimFor(new GameplayEvent.PokemonCaught(P, "cobblemon:eevee", List.of("normal"), false)));
        assertEquals(Optional.of(new XpClaim(XpSource.COBBLEMON, 20)),
                rules.claimFor(new GameplayEvent.PokemonCaught(P, "cobblemon:eevee", List.of("normal"), true)));
        assertEquals(Optional.of(new XpClaim(XpSource.COBBLEMON, 2)),
                rules.claimFor(new GameplayEvent.PokemonBattleWon(P, BattleKind.WILD)));
        assertEquals(Optional.of(new XpClaim(XpSource.COBBLEMON, 8)),
                rules.claimFor(new GameplayEvent.PokemonBattleWon(P, BattleKind.NPC)));
        assertEquals(Optional.of(new XpClaim(XpSource.COBBLEMON, 12)),
                rules.claimFor(new GameplayEvent.PokemonEvolved(P, "cobblemon:vaporeon")));
        assertEquals(Optional.of(new XpClaim(XpSource.COBBLEMON, 6)),
                rules.claimFor(new GameplayEvent.EggHatched(P, "cobblemon:eevee")));
        assertEquals(Optional.of(new XpClaim(XpSource.COBBLEMON, 10)),
                rules.claimFor(new GameplayEvent.PokedexEntryAdded(P, "cobblemon:eevee")));
        assertEquals(Optional.empty(), rules.claimFor(new GameplayEvent.PlayerLeft(P)));
        assertEquals(Optional.empty(), rules.claimFor(new GameplayEvent.ItemCrafted(P, "minecraft:torch", 4)));
        assertEquals(Optional.empty(), rules.claimFor(new GameplayEvent.ItemObtained(P, "minecraft:coal", 4)));
    }

    @Test
    void sourceCaps() {
        DailyXpTotals today = totals().plus(XpSource.LOGIN, 20, 1);
        assertDecision(0, Limit.SOURCE_CAP, rules.decide(new XpClaim(XpSource.LOGIN, 20), 1, today));
        assertDecision(20, Limit.NONE, rules.decide(new XpClaim(XpSource.LOGIN, 20), 1, totals()));

        assertCapped(XpSource.ACTIVE_TIME, 120);
        assertCapped(XpSource.QUEST, 160);
        assertCapped(XpSource.DAILY_CHALLENGE, 300);
        assertCapped(XpSource.DAILY_BONUS, 100);
        assertCapped(XpSource.MINING, 60);
        assertCapped(XpSource.COMBAT, 60);
        assertCapped(XpSource.COBBLEMON, 100);
    }

    private void assertCapped(XpSource source, long cap) {
        DailyXpTotals nearCap = totals().plus(source, cap - 3, 0);
        assertDecision(3, Limit.SOURCE_CAP, rules.decide(new XpClaim(source, 5), 1, nearCap));
        assertDecision(0, Limit.SOURCE_CAP, rules.decide(new XpClaim(source, 5), 1, totals().plus(source, cap, 0)));
        assertDecision(3, Limit.NONE, rules.decide(new XpClaim(source, 3), 1, nearCap));
    }

    @Test
    void oneChallengeOfEveryTierExactlyFillsTheChallengeCap() {
        DailyXpTotals today = totals();
        for (long xp : new long[] {50, 90, 160}) {
            XpDecision d = rules.decide(new XpClaim(XpSource.DAILY_CHALLENGE, xp), 1, today);
            assertDecision(xp, Limit.NONE, d);
            today = today.plus(XpSource.DAILY_CHALLENGE, d.granted(), 1);
        }
        assertDecision(0, Limit.SOURCE_CAP, rules.decide(new XpClaim(XpSource.DAILY_CHALLENGE, 50), 1, today));
        assertDecision(100, Limit.NONE, rules.decide(new XpClaim(XpSource.DAILY_BONUS, 100), 1, today));
    }

    @Test
    void globalCapCountsOnlyPassiveSources() {
        DailyXpTotals today = totals()
                .plus(XpSource.ACTIVE_TIME, 120, 24)
                .plus(XpSource.QUEST, 100, 10)
                .plus(XpSource.DAILY_CHALLENGE, 300, 3)
                .plus(XpSource.DAILY_BONUS, 100, 1)
                .plus(XpSource.LOGIN, 20, 1)
                .plus(XpSource.ADMIN, 10_000, 1);
        assertEquals(240, today.cappedTotal());
        DailyXpTotals full = today.plus(XpSource.MINING, 410, 30);
        assertEquals(650, full.cappedTotal());
        assertDecision(0, Limit.GLOBAL_CAP, rules.decide(new XpClaim(XpSource.COBBLEMON, 4), 1, full));
    }

    @Test
    void dailyPayoutsAreExemptFromTheGlobalCap() {
        DailyXpTotals passiveFull = totals().plus(XpSource.QUEST, 650, 10);
        assertEquals(650, passiveFull.cappedTotal());
        assertDecision(160, Limit.NONE, rules.decide(new XpClaim(XpSource.DAILY_CHALLENGE, 160), 1, passiveFull));
        assertDecision(100, Limit.NONE, rules.decide(new XpClaim(XpSource.DAILY_BONUS, 100), 1, passiveFull));
        DailyXpTotals withDailies = passiveFull.plus(XpSource.DAILY_CHALLENGE, 300, 3)
                .plus(XpSource.DAILY_BONUS, 100, 1);
        assertEquals(650, withDailies.cappedTotal());
    }

    @Test
    void globalCapOverridesSourceCapAsLastReduction() {
        DailyXpTotals today = totals().plus(XpSource.COBBLEMON, 95, 0).plus(XpSource.QUEST, 552, 0);
        assertEquals(647, today.cappedTotal());
        assertDecision(3, Limit.GLOBAL_CAP, rules.decide(new XpClaim(XpSource.COBBLEMON, 20), 1, today));
        assertDecision(3, Limit.GLOBAL_CAP, rules.decide(new XpClaim(XpSource.COBBLEMON, 4), 1, today));
    }

    @Test
    void adminBypassesCapsButNotMaxLevel() {
        DailyXpTotals full = totals().plus(XpSource.ACTIVE_TIME, 120, 0).plus(XpSource.QUEST, 160, 0)
                .plus(XpSource.DAILY_CHALLENGE, 300, 0).plus(XpSource.ADMIN, 1_000_000, 1);
        assertDecision(50_000, Limit.NONE, rules.decide(new XpClaim(XpSource.ADMIN, 50_000), 1, full));
        assertDecision(0, Limit.MAX_LEVEL, rules.decide(new XpClaim(XpSource.ADMIN, 50_000), 100, totals()));
        assertDecision(0, Limit.MAX_LEVEL, rules.decide(new XpClaim(XpSource.LOGIN, 20), 100, totals()));
    }

    @Test
    void questDiminishingBandEdges() {
        assertDecision(25, Limit.NONE, questDecision(0));
        assertDecision(25, Limit.NONE, questDecision(9));
        assertDecision(12, Limit.DIMINISHED, questDecision(10));
        assertDecision(12, Limit.DIMINISHED, questDecision(19));
        assertDecision(5, Limit.DIMINISHED, questDecision(20));
        assertDecision(5, Limit.DIMINISHED, questDecision(29));
        assertDecision(0, Limit.DIMINISHED, questDecision(30));
        assertDecision(0, Limit.DIMINISHED, questDecision(100));
    }

    private XpDecision questDecision(int alreadyCounted) {
        return rules.decide(new XpClaim(XpSource.QUEST, 25), 1, totals().plus(XpSource.QUEST, 0, alreadyCounted));
    }

    @Test
    void diminishedQuestThenSourceCapReportsLastStep() {
        DailyXpTotals today = totals().plus(XpSource.QUEST, 155, 12);
        assertDecision(5, Limit.SOURCE_CAP, rules.decide(new XpClaim(XpSource.QUEST, 25), 1, today));
        DailyXpTotals roomy = totals().plus(XpSource.QUEST, 100, 12);
        assertDecision(12, Limit.DIMINISHED, rules.decide(new XpClaim(XpSource.QUEST, 25), 1, roomy));
    }

    @Test
    void addXpLevelsUpRepeatedly() {
        assertEquals(new LevelProgress(1, 111), rules.addXp(1, 0, 111));
        assertEquals(new LevelProgress(2, 0), rules.addXp(1, 0, 112));
        assertEquals(new LevelProgress(3, 1), rules.addXp(1, 100, 12 + 125 + 1));
        long toTen = 0;
        for (int level = 1; level < 10; level++) {
            toTen += rules.xpForNextLevel(level);
        }
        assertEquals(new LevelProgress(10, 7), rules.addXp(1, 0, toTen + 7));
        assertEquals(new LevelProgress(5, 30), rules.addXp(5, 30, 0));
    }

    @Test
    void addXpClampsAtMaxLevel() {
        assertEquals(new LevelProgress(100, 0), rules.addXp(99, 4000, 718));
        assertEquals(new LevelProgress(100, 0), rules.addXp(99, 4000, 1_000_000));
        assertEquals(new LevelProgress(100, 0), rules.addXp(1, 0, Long.MAX_VALUE / 2));
        assertEquals(new LevelProgress(100, 0), rules.addXp(100, 0, 500));
        assertEquals(new LevelProgress(99, 4717), rules.addXp(99, 4000, 717));
        assertThrows(IllegalArgumentException.class, () -> rules.addXp(101, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> rules.addXp(0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> rules.addXp(1, 0, -1));
    }

    @Test
    void perkTargetsAndMilestones() {
        assertEquals(PerkTargets.NONE, rules.perkTargets(1));
        assertEquals(PerkTargets.NONE, rules.perkTargets(9));
        assertEquals(new PerkTargets(2, 0, 0), rules.perkTargets(10));
        assertEquals(new PerkTargets(4, 1, 0), rules.perkTargets(20));
        assertEquals(new PerkTargets(4, 1, 1), rules.perkTargets(25));
        assertEquals(new PerkTargets(20, 5, 4), rules.perkTargets(100));

        List<Integer> levels = rules.milestonesBetween(4, 15).stream().map(LevelMilestone::level).toList();
        assertEquals(List.of(5, 10, 15), levels);
        assertTrue(rules.milestonesBetween(5, 5).isEmpty());
        assertTrue(rules.milestonesBetween(20, 10).isEmpty());
        assertEquals(List.of(100), rules.milestonesBetween(99, 100).stream().map(LevelMilestone::level).toList());
        assertEquals(10_000, rules.milestonesBetween(9, 10).get(0).coins());
    }

    private static void assertDecision(long granted, Limit limit, XpDecision decision) {
        assertEquals(granted, decision.granted(), "granted");
        assertEquals(limit, decision.limit(), "limit");
    }
}
