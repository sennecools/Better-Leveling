package com.betterleveling.daily;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyContext;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.daily.DailyPlanner;
import com.betterleveling.core.daily.DailyProgress;
import com.betterleveling.core.daily.QuestRef;
import com.betterleveling.core.event.BattleKind;
import com.betterleveling.core.event.GameplayEvent;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfiguredDailyPlannerTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000042");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 15);
    private static final DailyContext NONE = new DailyContext(false, false, List.of());
    private static final List<QuestRef> FRONTIER = List.of(new QuestRef("A1", "Getting Started", 1),
            new QuestRef("B2", "Into the Mines", 2), new QuestRef("C3", "Smelting", 2),
            new QuestRef("D4", "The Nether", 3), new QuestRef("E5", "Enchanting", 3));
    private static final DailyContext ALL = new DailyContext(true, true, FRONTIER);
    private static final DailyContext TWO_QUESTS = new DailyContext(false, true, FRONTIER.subList(0, 2));
    private static final BetterLevelingConfig DEFAULTS = BetterLevelingConfig.defaults();
    private static final ConfiguredDailyPlanner PLANNER = new ConfiguredDailyPlanner(DEFAULTS);
    private static final List<ChallengeTemplate> FOUR_GENERIC = List.of(
            t("g1", ChallengeType.MINE_BLOCK, "*", 10, 1),
            t("g2", ChallengeType.KILL_MOB, "*", 5, 1),
            t("g3", ChallengeType.CRAFT_ITEM, "*", 8, 1),
            t("g4", ChallengeType.ACTIVE_TIME, "*", 30, 1));

    private static SplittableRandom rng(int salt) {
        return rng(DAY, salt);
    }

    private static SplittableRandom rng(LocalDate day, int salt) {
        return new SplittableRandom(DailyPlanner.seed(P, day, salt));
    }

    private static BetterLevelingConfig withDaily(int picks, int questWeight, long challengeCoins, long bonusCoins,
                                                  List<ChallengeTemplate> templates) {
        return withDaily(picks, questWeight, challengeCoins, bonusCoins, templates, Map.of());
    }

    private static BetterLevelingConfig withDaily(int picks, int questWeight, long challengeCoins, long bonusCoins,
                                                  List<ChallengeTemplate> templates,
                                                  Map<String, DailyConfig.Reward> tierRewards) {
        DailyConfig d = DEFAULTS.daily();
        DailyConfig daily = new DailyConfig(d.resetZone(), picks, d.rerollsPerDay(), d.freeRerollsPerDay(),
                d.rerollPrice(), d.bonusPrice(), challengeCoins, bonusCoins, questWeight, d.retentionDays(), templates,
                tierRewards);
        return new BetterLevelingConfig(DEFAULTS.configVersion(), DEFAULTS.progression(), DEFAULTS.xp(), daily,
                DEFAULTS.cosmetics(), DEFAULTS.presentation(), DEFAULTS.integrations(), DEFAULTS.storage());
    }

    private static ChallengeTemplate t(String id, ChallengeType type, String target, int amount, int weight) {
        return new ChallengeTemplate(id, type, target, amount, weight, "Do " + id);
    }

    private static ChallengeTemplate t(String id, String tier, int minLevel, int maxLevel) {
        return new ChallengeTemplate(id, ChallengeType.MINE_BLOCK, "*", 10, 1, "Do " + id, tier, minLevel, maxLevel);
    }

    private static ChallengeTemplate t(String id, ChallengeType type, String target, String tier, int weight) {
        return new ChallengeTemplate(id, type, target, 10, weight, "Do " + id, tier, 1, 100);
    }

    private static DailyAssignment from(int slot, ChallengeTemplate t, boolean bonus) {
        return new DailyAssignment(slot, t.id(), t.type(), t.target(), t.description(), t.amount(), 0, bonus, 1, 1,
                false);
    }

    private static List<String> ids(DailyDay day) {
        return day.assignments().stream().map(DailyAssignment::templateId).toList();
    }

    private static List<String> keys(DailyDay day) {
        return day.assignments().stream().map(a -> a.type() + " " + a.target()).toList();
    }

    private static void assertDistinctKeys(DailyDay day) {
        assertEquals(day.assignments().size(), Set.copyOf(keys(day)).size(), () -> ids(day) + " " + keys(day));
    }

    private static void assertDefaultReward(DailyAssignment a) {
        DailyConfig.Reward tier = DEFAULTS.daily().tierRewards().get(DEFAULTS.daily().tierFor(a.templateId()));
        assertEquals(a.bonus() ? DEFAULTS.xp().dailyBonusXp() : tier.xp(), a.xpReward(), a.templateId());
        assertEquals(a.bonus() ? DEFAULTS.daily().bonusCoins() : tier.coins(), a.coinReward(), a.templateId());
    }

    private static DailyDay dayOf(DailyAssignment... assignments) {
        boolean bonus = List.of(assignments).stream().anyMatch(DailyAssignment::bonus);
        return new DailyDay(P, DAY, 0, bonus, List.of(assignments));
    }

    private static DailyAssignment a(int slot, ChallengeType type, String target, int required) {
        return new DailyAssignment(slot, "t" + slot, type, target, "d", required, 0, false, 35, 5, false);
    }

    private static DailyAssignment quest(int slot, String questId) {
        return new DailyAssignment(slot, "quest", ChallengeType.COMPLETE_QUEST, questId, "Complete quest: " + questId,
                1, 0, true, 60, 9, false);
    }

    private static List<DailyAssignment> regular(DailyDay day) {
        return day.assignments().stream().filter(x -> !x.bonus()).toList();
    }

    private static List<DailyAssignment> bonuses(DailyDay day) {
        return day.assignments().stream().filter(DailyAssignment::bonus).toList();
    }

    @Test
    void generationIsDeterministicPerPlayerAndDay() {
        DailyDay first = PLANNER.generate(P, DAY, ALL, rng(0));
        assertEquals(first, PLANNER.generate(P, DAY, ALL, rng(0)));
        assertEquals(P, first.player());
        assertEquals(DAY, first.day());
        assertEquals(0, first.rerollsUsed());
        assertTrue(first.bonusPurchased());
        assertEquals(List.of(0, 1, 2), regular(first).stream().map(DailyAssignment::slot).toList());
        assertEquals(3, regular(first).stream().map(DailyAssignment::templateId).distinct().count());
        for (DailyAssignment a : first.assignments()) {
            assertEquals(0, a.progress());
            assertFalse(a.paid());
            assertDefaultReward(a);
        }
    }

    @Test
    void nextDayResetsToFreshAssignments() {
        LocalDate tomorrow = DAY.plusDays(1);
        DailyDay next = PLANNER.generate(P, tomorrow, NONE, rng(tomorrow, 0));
        assertEquals(tomorrow, next.day());
        assertEquals(0, next.rerollsUsed());
        assertTrue(next.assignments().stream().allMatch(a -> a.progress() == 0 && !a.paid()));
        Set<List<String>> distinct = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            LocalDate d = DAY.plusDays(i);
            distinct.add(PLANNER.generate(P, d, NONE, rng(d, 0)).assignments().stream()
                    .map(DailyAssignment::templateId).toList());
        }
        assertTrue(distinct.size() > 1, "different days should vary");
    }

    @Test
    void upToThreeDistinctQuestBonusChoicesFromTheFrontier() {
        Set<String> seen = new HashSet<>();
        for (int salt = 0; salt < 200; salt++) {
            DailyDay day = PLANNER.generate(P, DAY, ALL, rng(salt));
            List<DailyAssignment> bonus = bonuses(day);
            assertEquals(3, bonus.size());
            assertEquals(List.of(3, 4, 5), bonus.stream().map(DailyAssignment::slot).toList());
            assertEquals(3, bonus.stream().map(DailyAssignment::target).distinct().count());
            for (DailyAssignment b : bonus) {
                assertEquals(ChallengeType.COMPLETE_QUEST, b.type());
                assertEquals(DailyAssignment.QUEST_TEMPLATE_ID, b.templateId());
                assertEquals(1, b.required());
                String title = FRONTIER.stream().filter(q -> q.questId().equals(b.target())).findFirst()
                        .orElseThrow().title();
                assertEquals("Complete quest: " + title, b.description());
                seen.add(b.target());
            }
            assertTrue(regular(day).stream().noneMatch(x -> x.type() == ChallengeType.COMPLETE_QUEST));
        }
        assertEquals(5, seen.size());
        DailyDay small = PLANNER.generate(P, DAY, TWO_QUESTS, rng(0));
        assertEquals(Set.of("A1", "B2"), Set.copyOf(bonuses(small).stream().map(DailyAssignment::target).toList()));
    }

    @Test
    void oneGenericBonusWhenNoQuestIsEligible() {
        DailyContext disabled = new DailyContext(false, false, FRONTIER);
        DailyContext empty = new DailyContext(false, true, List.of());
        ConfiguredDailyPlanner noWeight = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0,
                DEFAULTS.daily().templates()));
        for (int salt = 0; salt < 200; salt++) {
            for (DailyDay day : List.of(PLANNER.generate(P, DAY, disabled, rng(salt)),
                    PLANNER.generate(P, DAY, empty, rng(salt)), noWeight.generate(P, DAY, ALL, rng(salt)))) {
                List<DailyAssignment> bonus = bonuses(day);
                assertEquals(1, bonus.size());
                assertEquals(3, bonus.get(0).slot());
                assertEquals(ChallengeType.Requirement.NONE, bonus.get(0).type().requirement());
                assertTrue(regular(day).stream().noneMatch(x -> x.templateId().equals(bonus.get(0).templateId())));
            }
        }
    }

    @Test
    void genericBonusTakesTheLastUnusedGenericTemplate() {
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(4, 0, 0, 0, List.of(
                t("g1", ChallengeType.MINE_BLOCK, "*", 10, 1), t("g2", ChallengeType.KILL_MOB, "*", 5, 1),
                t("g3", ChallengeType.CRAFT_ITEM, "*", 8, 1), t("g4", ChallengeType.ACTIVE_TIME, "*", 30, 1),
                t("g5", ChallengeType.OBTAIN_ITEM, "*", 30, 1))));
        DailyDay day = planner.generate(P, DAY, NONE, rng(0));
        assertEquals(5, day.assignments().size());
        assertEquals(1, bonuses(day).size());
        Set<String> regularIds = Set.copyOf(regular(day).stream().map(DailyAssignment::templateId).toList());
        assertFalse(regularIds.contains(bonuses(day).get(0).templateId()));
    }

    @Test
    void withoutIntegrationsOnlyGenericTemplatesAreDrawn() {
        for (int salt = 0; salt < 300; salt++) {
            for (DailyAssignment a : PLANNER.generate(P, DAY, NONE, rng(salt)).assignments()) {
                assertEquals(ChallengeType.Requirement.NONE, a.type().requirement(), a.templateId());
            }
        }
    }

    @Test
    void cobblemonTemplatesAreRegularCandidatesWhenSupported() {
        boolean sawCobblemon = false;
        for (int salt = 0; salt < 300; salt++) {
            sawCobblemon |= regular(PLANNER.generate(P, DAY, ALL, rng(salt))).stream()
                    .anyMatch(x -> x.type().requirement() == ChallengeType.Requirement.COBBLEMON);
        }
        assertTrue(sawCobblemon);
    }

    @Test
    void rerollOfRegularSlotExcludesTheDay() {
        for (int salt = 0; salt < 200; salt++) {
            DailyDay day = PLANNER.generate(P, DAY, ALL, rng(salt));
            Set<String> used = new HashSet<>(day.assignments().stream().map(DailyAssignment::templateId).toList());
            for (int slot = 0; slot < 3; slot++) {
                DailyAssignment next = PLANNER.reroll(day, slot, ALL, rng(salt * 10 + slot + 1));
                assertEquals(slot, next.slot());
                assertFalse(next.bonus());
                assertNotEquals(ChallengeType.COMPLETE_QUEST, next.type());
                assertFalse(used.contains(next.templateId()), next.templateId());
                assertEquals(DEFAULTS.daily().tierFor(day.slot(slot).orElseThrow().templateId()),
                        DEFAULTS.daily().tierFor(next.templateId()));
                assertDefaultReward(next);
            }
        }
    }

    @Test
    void tryRerollIsEmptyWhenEveryTemplateIsOnTheDay() {
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, FOUR_GENERIC));
        for (int salt = 0; salt < 100; salt++) {
            DailyDay day = planner.generate(P, DAY, NONE, rng(salt));
            assertEquals(4, Set.copyOf(ids(day)).size());
            for (int slot = 0; slot < 4; slot++) {
                assertEquals(Optional.empty(), planner.tryReroll(day, slot, NONE, rng(salt + 1)));
            }
        }
    }

    @Test
    void rerollStaysInTheTierAndTryRerollIsEmptyWithoutASpare() {
        List<ChallengeTemplate> templates = List.of(t("m1", "medium", 1, 100), t("m2", "medium", 1, 100),
                t("m3", "medium", 1, 100), t("h1", "hard", 1, 100), t("h2", "hard", 1, 100),
                t("e1", "expert", 1, 100));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 7, 0, templates,
                Map.of("hard", new DailyConfig.Reward(90, 900))));
        DailyDay day = dayOf(from(0, templates.get(0), false), from(1, templates.get(3), false),
                from(2, templates.get(5), false));
        Set<String> medium = new HashSet<>();
        for (int salt = 0; salt < 100; salt++) {
            medium.add(planner.tryReroll(day, 0, NONE, rng(salt)).orElseThrow().templateId());
            DailyAssignment hard = planner.tryReroll(day, 1, NONE, rng(salt)).orElseThrow();
            assertEquals("h2", hard.templateId());
            assertEquals(1, hard.slot());
            assertEquals(90, hard.xpReward());
            assertEquals(900, hard.coinReward());
            assertEquals(Optional.empty(), planner.tryReroll(day, 2, NONE, rng(salt)));
        }
        assertEquals(Set.of("m2", "m3"), medium);
    }

    @Test
    void rerollOnlyOffersTemplatesForTheCurrentLevel() {
        List<ChallengeTemplate> templates = List.of(t("low", "medium", 1, 19), t("high", "medium", 20, 100),
                t("h1", "hard", 1, 100), t("h2", "hard", 1, 100), t("m1", "medium", 1, 100));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(1, 0, 0, 0, templates));
        DailyDay day = dayOf(from(0, templates.get(4), false));
        for (int salt = 0; salt < 50; salt++) {
            assertEquals("low", planner.tryReroll(day, 0, NONE.withLevel(19), rng(salt)).orElseThrow().templateId());
            assertEquals("high", planner.tryReroll(day, 0, NONE.withLevel(20), rng(salt)).orElseThrow().templateId());
            assertEquals(Optional.empty(), planner.tryReroll(day, 0, NONE.withLevel(101), rng(salt)));
        }
    }

    @Test
    void rerollOfQuestBonusPicksAQuestNotShownElseGeneric() {
        for (int salt = 0; salt < 100; salt++) {
            DailyDay day = PLANNER.generate(P, DAY, ALL, rng(salt));
            Set<String> shown = Set.copyOf(bonuses(day).stream().map(DailyAssignment::target).toList());
            DailyAssignment next = PLANNER.reroll(day, 4, ALL, rng(salt + 1));
            assertEquals(4, next.slot());
            assertTrue(next.bonus());
            assertEquals(ChallengeType.COMPLETE_QUEST, next.type());
            assertFalse(shown.contains(next.target()), next.target());
            assertEquals(DEFAULTS.xp().dailyBonusXp(), next.xpReward());
        }
        DailyDay exhausted = PLANNER.generate(P, DAY, TWO_QUESTS, rng(0));
        DailyAssignment fallback = PLANNER.reroll(exhausted, 3, TWO_QUESTS, rng(1));
        assertTrue(fallback.bonus());
        assertEquals(3, fallback.slot());
        assertEquals(ChallengeType.Requirement.NONE, fallback.type().requirement());
        assertTrue(exhausted.assignments().stream().noneMatch(x -> x.templateId().equals(fallback.templateId())));
    }

    @Test
    void rerollOfGenericBonusDiffersFromCurrent() {
        List<ChallengeTemplate> five = new ArrayList<>(FOUR_GENERIC);
        five.add(t("g5", ChallengeType.OBTAIN_ITEM, "*", 30, 1));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, five));
        DailyDay day = planner.generate(P, DAY, NONE, rng(0));
        DailyAssignment current = bonuses(day).get(0);
        DailyAssignment next = planner.reroll(day, current.slot(), NONE, rng(1));
        assertTrue(next.bonus());
        assertFalse(ids(day).contains(next.templateId()), next.templateId());
        DailyAssignment withQuest = PLANNER.reroll(dayOf(a(0, ChallengeType.MINE_BLOCK, "*", 5),
                new DailyAssignment(3, "mine_any", ChallengeType.MINE_BLOCK, "*", "d", 5, 0, true, 60, 0, false)),
                3, TWO_QUESTS, rng(2));
        assertEquals(ChallengeType.COMPLETE_QUEST, withQuest.type());
    }

    @Test
    void rerollRejectsMissingCompletedAndClaimedBonusSlots() {
        DailyDay day = PLANNER.generate(P, DAY, ALL, rng(0));
        assertThrows(IllegalArgumentException.class, () -> PLANNER.reroll(day, 9, ALL, rng(1)));
        DailyAssignment s0 = day.slot(0).orElseThrow();
        DailyDay doneRegular = day.with(s0.withAddedProgress(s0.required()));
        assertThrows(IllegalArgumentException.class, () -> PLANNER.reroll(doneRegular, 0, ALL, rng(1)));
        DailyDay claimed = day.with(day.slot(3).orElseThrow().withAddedProgress(1).markPaid());
        assertThrows(IllegalArgumentException.class, () -> PLANNER.reroll(claimed, 3, ALL, rng(1)));
        assertThrows(IllegalArgumentException.class, () -> PLANNER.reroll(claimed, 4, ALL, rng(1)));
        assertEquals(1, PLANNER.reroll(claimed, 1, ALL, rng(1)).slot());
    }

    @Test
    void bonusMethodAddsANewChoiceAfterTheLastSlot() {
        DailyDay day = PLANNER.generate(P, DAY, ALL, rng(0));
        DailyAssignment extra = PLANNER.bonus(day, ALL, rng(-1));
        assertEquals(6, extra.slot());
        assertTrue(extra.bonus());
        assertTrue(bonuses(day).stream().noneMatch(b -> b.target().equals(extra.target())));
    }

    @Test
    void onlyTheFirstCompletedBonusPaysAndOthersStopProgressing() {
        DailyDay day = dayOf(a(0, ChallengeType.MINE_BLOCK, "*", 5), quest(3, "A1"), quest(4, "B2"),
                new DailyAssignment(5, "kill_any", ChallengeType.KILL_MOB, "*", "d", 2, 0, true, 60, 9, false));
        day = PLANNER.apply(day, new GameplayEvent.MobKilled(P, "minecraft:zombie", true)).day();
        assertEquals(1, day.slot(5).orElseThrow().progress());

        DailyProgress first = PLANNER.apply(day, new GameplayEvent.QuestCompleted(P, "A1", 1));
        assertEquals(1, first.newlyCompleted().size());
        assertEquals(3, first.newlyCompleted().get(0).slot());
        DailyDay settled = first.day().with(first.newlyCompleted().get(0).markPaid());

        DailyProgress second = PLANNER.apply(settled, new GameplayEvent.QuestCompleted(P, "B2", 1));
        assertTrue(second.newlyCompleted().isEmpty());
        assertEquals(settled, second.day());
        DailyProgress kill = PLANNER.apply(settled, new GameplayEvent.MobKilled(P, "minecraft:zombie", true));
        assertTrue(kill.newlyCompleted().isEmpty());
        assertEquals(1, kill.day().slot(5).orElseThrow().progress());
        assertEquals(0, kill.day().slot(0).orElseThrow().progress());
        DailyProgress mine = PLANNER.apply(settled, new GameplayEvent.BlockMined(P, "minecraft:stone"));
        assertEquals(1, mine.day().slot(0).orElseThrow().progress());
    }

    @Test
    void twoBonusesCompletingOnOneEventPayOnlyTheFirst() {
        DailyDay day = dayOf(
                new DailyAssignment(3, "mine_any", ChallengeType.MINE_BLOCK, "*", "d", 1, 0, true, 60, 9, false),
                new DailyAssignment(4, "mine_stone", ChallengeType.MINE_BLOCK, "minecraft:stone", "d", 1, 0, true,
                        60, 9, false));
        DailyProgress result = PLANNER.apply(day, new GameplayEvent.BlockMined(P, "minecraft:stone"));
        assertEquals(1, result.newlyCompleted().size());
        assertEquals(3, result.newlyCompleted().get(0).slot());
        assertEquals(0, result.day().slot(4).orElseThrow().progress());
    }

    @Test
    void itemRulesMatchTargetOrWildcardAndAddCount() {
        DailyDay day = dayOf(a(0, ChallengeType.CRAFT_ITEM, "minecraft:bread", 16),
                a(1, ChallengeType.CRAFT_ITEM, "*", 64), a(2, ChallengeType.OBTAIN_ITEM, "minecraft:coal", 24));
        DailyDay after = PLANNER.apply(day, new GameplayEvent.ItemCrafted(P, "minecraft:bread", 4)).day();
        assertEquals(List.of(4, 4, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.ItemCrafted(P, "minecraft:stick", 3)).day();
        assertEquals(List.of(4, 7, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.ItemObtained(P, "minecraft:coal", 5)).day();
        assertEquals(List.of(4, 7, 5), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.ItemObtained(P, "minecraft:iron_ingot", 5)).day();
        assertEquals(List.of(4, 7, 5), progress(after));
    }

    @Test
    void mineBlockMatchesTargetOrWildcard() {
        DailyDay day = dayOf(a(0, ChallengeType.MINE_BLOCK, "minecraft:stone", 5),
                a(1, ChallengeType.MINE_BLOCK, "*", 5));
        DailyDay after = PLANNER.apply(day, new GameplayEvent.BlockMined(P, "minecraft:dirt")).day();
        assertEquals(List.of(0, 1), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.BlockMined(P, "minecraft:stone")).day();
        assertEquals(List.of(1, 2), progress(after));
    }

    @Test
    void killMobMatchesExactOrHostileWildcard() {
        DailyDay day = dayOf(a(0, ChallengeType.KILL_MOB, "minecraft:cow", 5), a(1, ChallengeType.KILL_MOB, "*", 5));
        DailyDay after = PLANNER.apply(day, new GameplayEvent.MobKilled(P, "minecraft:cow", false)).day();
        assertEquals(List.of(1, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.MobKilled(P, "minecraft:zombie", true)).day();
        assertEquals(List.of(1, 1), progress(after));
    }

    @Test
    void activeTimeAddsMinutes() {
        DailyDay day = dayOf(a(0, ChallengeType.ACTIVE_TIME, "*", 30));
        assertEquals(List.of(5), progress(PLANNER.apply(day, new GameplayEvent.ActivePlaytime(P, 5)).day()));
    }

    @Test
    void cobblemonRulesMatch() {
        DailyDay day = dayOf(a(0, ChallengeType.CATCH_POKEMON, "*", 5),
                a(1, ChallengeType.CATCH_POKEMON, "cobblemon:pikachu", 5), a(2, ChallengeType.CATCH_TYPE, "fire", 5),
                a(3, ChallengeType.DEFEAT_WILD, "*", 5), a(4, ChallengeType.DEFEAT_NPC, "*", 5),
                a(5, ChallengeType.EVOLVE_POKEMON, "*", 5), a(6, ChallengeType.HATCH_EGG, "*", 5));
        DailyDay after = PLANNER.apply(day, new GameplayEvent.PokemonCaught(P, "cobblemon:charmander",
                List.of("fire"), false)).day();
        assertEquals(List.of(1, 0, 1, 0, 0, 0, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.PokemonCaught(P, "cobblemon:pikachu", List.of("electric"),
                true)).day();
        assertEquals(List.of(2, 1, 1, 0, 0, 0, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.PokemonBattleWon(P, BattleKind.WILD)).day();
        assertEquals(List.of(2, 1, 1, 1, 0, 0, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.PokemonBattleWon(P, BattleKind.NPC)).day();
        assertEquals(List.of(2, 1, 1, 1, 1, 0, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.PokemonEvolved(P, "cobblemon:charmeleon")).day();
        assertEquals(List.of(2, 1, 1, 1, 1, 1, 0), progress(after));
        after = PLANNER.apply(after, new GameplayEvent.EggHatched(P, "cobblemon:eevee")).day();
        assertEquals(List.of(2, 1, 1, 1, 1, 1, 1), progress(after));
        assertEquals(after, PLANNER.apply(after, new GameplayEvent.PokedexEntryAdded(P, "cobblemon:eevee")).day());
    }

    @Test
    void questMatchesOnlyItsId() {
        DailyDay day = dayOf(quest(3, "A1"));
        DailyProgress other = PLANNER.apply(day, new GameplayEvent.QuestCompleted(P, "B2", 1));
        assertEquals(day, other.day());
        assertTrue(other.newlyCompleted().isEmpty());
        DailyProgress hit = PLANNER.apply(day, new GameplayEvent.QuestCompleted(P, "A1", 1));
        assertEquals(1, hit.newlyCompleted().size());
        assertTrue(hit.day().slot(3).orElseThrow().completed());
    }

    @Test
    void progressClampsAndNewlyCompletedIsReportedOnce() {
        DailyDay day = dayOf(a(0, ChallengeType.CRAFT_ITEM, "*", 10));
        DailyProgress first = PLANNER.apply(day, new GameplayEvent.ItemCrafted(P, "minecraft:stick", 64));
        assertEquals(List.of(10), progress(first.day()));
        assertEquals(1, first.newlyCompleted().size());
        DailyAssignment done = first.newlyCompleted().get(0);
        assertFalse(done.paid());
        assertEquals(35, done.xpReward());
        assertEquals(5, done.coinReward());
        DailyDay settled = first.day().with(done.markPaid());
        DailyProgress again = PLANNER.apply(settled, new GameplayEvent.ItemCrafted(P, "minecraft:stick", 1));
        assertTrue(again.newlyCompleted().isEmpty());
        assertEquals(settled, again.day());
    }

    @Test
    void unmatchedEventReturnsSameDayAndNoCompletions() {
        DailyDay day = dayOf(a(0, ChallengeType.MINE_BLOCK, "*", 5));
        DailyProgress result = PLANNER.apply(day, new GameplayEvent.PlayerJoined(P, "Steve"));
        assertSame(day, result.day());
        assertTrue(result.newlyCompleted().isEmpty());
        assertEquals(day, PLANNER.apply(day, new GameplayEvent.ActivePlaytime(P, 5)).day());
    }

    @Test
    void weightsDecideWithinATier() {
        List<ChallengeTemplate> templates = List.of(t("heavy", ChallengeType.MINE_BLOCK, "*", 10, 97),
                t("l1", ChallengeType.KILL_MOB, "*", 5, 1), t("l2", ChallengeType.CRAFT_ITEM, "*", 8, 1),
                t("l3", ChallengeType.ACTIVE_TIME, "*", 30, 1));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(1, 0, 0, 0, templates));
        int heavy = 0;
        for (int salt = 0; salt < 1000; salt++) {
            if (regular(planner.generate(P, DAY, NONE, rng(salt))).get(0).templateId().equals("heavy")) {
                heavy++;
            }
        }
        assertTrue(heavy > 920 && heavy < 1000, "heavy drawn " + heavy + " times");
    }

    @Test
    void tierRewardsPayRegularPicksAndMissingTiersPayFlat() {
        List<ChallengeTemplate> templates = List.of(t("m1", "medium", 1, 100), t("h1", "hard", 1, 100),
                t("e1", "expert", 1, 100), t("m2", "medium", 1, 100), t("h2", "hard", 1, 100),
                t("e2", "expert", 1, 100));
        BetterLevelingConfig config = withDaily(5, 0, 7, 11, templates,
                Map.of("hard", new DailyConfig.Reward(90, 900), "expert", new DailyConfig.Reward(160, 1600)));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(config);
        long flat = config.xp().dailyChallengeXp();
        Map<String, List<Long>> expected = Map.of("medium", List.of(flat, 7L), "hard", List.of(90L, 900L),
                "expert", List.of(160L, 1600L));
        Set<String> tiers = new HashSet<>();
        for (int salt = 0; salt < 100; salt++) {
            DailyDay day = planner.generate(P, DAY, NONE, rng(salt));
            assertEquals(6, Set.copyOf(ids(day)).size());
            for (DailyAssignment a : regular(day)) {
                String tier = config.daily().tierFor(a.templateId());
                tiers.add(tier);
                assertEquals(expected.get(tier), List.of(a.xpReward(), a.coinReward()), a.templateId());
            }
            DailyAssignment bonus = bonuses(day).get(0);
            assertEquals(config.xp().dailyBonusXp(), bonus.xpReward());
            assertEquals(11, bonus.coinReward());
        }
        assertEquals(Set.of("medium", "hard", "expert"), tiers);
    }

    @Test
    void slotsCycleThroughTheTiers() {
        List<ChallengeTemplate> templates = List.of(t("m1", "medium", 1, 100), t("m2", "medium", 1, 100),
                t("m3", "medium", 1, 100), t("h1", "hard", 1, 100), t("h2", "hard", 1, 100),
                t("e1", "expert", 1, 100), t("e2", "expert", 1, 100));
        BetterLevelingConfig config = withDaily(4, 0, 0, 0, templates);
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(config);
        for (int salt = 0; salt < 100; salt++) {
            DailyDay day = planner.generate(P, DAY, NONE, rng(salt));
            assertEquals(List.of("medium", "hard", "expert", "medium"),
                    regular(day).stream().map(a -> config.daily().tierFor(a.templateId())).toList());
            assertEquals(5, Set.copyOf(ids(day)).size());
        }
    }

    @Test
    void aScarceTierIsFilledFromTheOtherTiers() {
        List<ChallengeTemplate> templates = List.of(t("m1", "medium", 1, 100), t("m2", "medium", 1, 100),
                t("h1", "hard", 1, 100), t("e1", "expert", 50, 100));
        BetterLevelingConfig config = withDaily(3, 0, 0, 0, templates);
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(config);
        for (int salt = 0; salt < 100; salt++) {
            DailyDay low = planner.generate(P, DAY, NONE, rng(salt));
            assertEquals(List.of("medium", "hard", "medium"),
                    regular(low).stream().map(a -> config.daily().tierFor(a.templateId())).toList());
            assertEquals(3, Set.copyOf(ids(low)).size());
            assertTrue(bonuses(low).isEmpty());
            DailyDay high = planner.generate(P, DAY, NONE.withLevel(50), rng(salt));
            assertEquals("e1", high.slot(2).orElseThrow().templateId());
        }
    }

    @Test
    void picksAndBonusesNeverShareTypeAndTargetAcrossTiers() {
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, List.of(
                t("m_ores", ChallengeType.MINE_BLOCK, "#c:ores", "medium", 1000),
                t("m_time", ChallengeType.ACTIVE_TIME, "*", "medium", 1),
                t("h_ores", ChallengeType.MINE_BLOCK, "#c:ores", "hard", 1000),
                t("h_coal", ChallengeType.OBTAIN_ITEM, "minecraft:coal", "hard", 1),
                t("e_ores", ChallengeType.MINE_BLOCK, "#c:ores", "expert", 1000),
                t("e_kill", ChallengeType.KILL_MOB, "*", "expert", 1),
                t("e_craft", ChallengeType.CRAFT_ITEM, "*", "expert", 1))));
        for (int salt = 0; salt < 200; salt++) {
            DailyDay day = planner.generate(P, DAY, NONE, rng(salt));
            assertEquals(4, day.assignments().size());
            assertDistinctKeys(day);
            assertDistinctKeys(day.with(planner.bonus(day, NONE, rng(salt + 1))));
        }
    }

    @Test
    void theSameTargetOfAnotherTypeIsNotADuplicate() {
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(2, 0, 0, 0, List.of(
                t("m_mine", ChallengeType.MINE_BLOCK, "*", "medium", 1),
                t("h_mine", ChallengeType.MINE_BLOCK, "*", "hard", 1000),
                t("h_kill", ChallengeType.KILL_MOB, "*", "hard", 1))));
        for (int salt = 0; salt < 100; salt++) {
            assertEquals(List.of("m_mine", "h_kill", "h_mine"), ids(planner.generate(P, DAY, NONE, rng(salt))));
        }
    }

    @Test
    void aTierWithOnlyASharedTargetStillFillsItsSlotAndTheBonus() {
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, List.of(
                t("m_ores", ChallengeType.MINE_BLOCK, "#c:ores", "medium", 1),
                t("h_ores", ChallengeType.MINE_BLOCK, "#c:ores", "hard", 1),
                t("e_ores", ChallengeType.MINE_BLOCK, "#c:ores", "expert", 1000),
                t("e_time", ChallengeType.ACTIVE_TIME, "*", "expert", 1))));
        for (int salt = 0; salt < 100; salt++) {
            assertEquals(List.of("m_ores", "h_ores", "e_time", "e_ores"),
                    ids(planner.generate(P, DAY, NONE, rng(salt))));
        }
    }

    @Test
    void rerollingEverySlotInTurnKeepsTypeAndTargetDistinct() {
        List<ChallengeTemplate> templates = new ArrayList<>();
        for (String tier : List.of("medium", "hard", "expert")) {
            templates.add(t(tier + "_ores", ChallengeType.MINE_BLOCK, "#c:ores", tier, 1000));
            templates.add(t(tier + "_time", ChallengeType.ACTIVE_TIME, "*", tier, 100));
            templates.add(t(tier + "_kill", ChallengeType.KILL_MOB, "*", tier, 10));
            templates.add(t(tier + "_craft", ChallengeType.CRAFT_ITEM, "*", tier, 1));
            templates.add(t(tier + "_coal", ChallengeType.OBTAIN_ITEM, "minecraft:coal", tier, 1));
        }
        BetterLevelingConfig config = withDaily(3, 15, 0, 0, templates);
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(config);
        DailyContext oneQuest = new DailyContext(false, true, FRONTIER.subList(0, 1));
        for (int salt = 0; salt < 200; salt++) {
            DailyDay day = planner.generate(P, DAY, NONE, rng(salt));
            assertDistinctKeys(day);
            for (int slot = 0; slot < 4; slot++) {
                DailyAssignment current = day.slot(slot).orElseThrow();
                DailyAssignment next = planner.tryReroll(day, slot, NONE, rng(salt + slot + 1)).orElseThrow();
                assertEquals(slot, next.slot());
                assertEquals(current.bonus(), next.bonus());
                assertEquals(config.daily().tierFor(current.templateId()), config.daily().tierFor(next.templateId()));
                assertFalse(keys(day).contains(next.type() + " " + next.target()), next.templateId());
                day = day.with(next);
                assertDistinctKeys(day);
            }
            DailyDay quest = planner.generate(P, DAY, oneQuest, rng(salt));
            DailyAssignment generic = planner.tryReroll(quest, 3, oneQuest, rng(salt + 1)).orElseThrow();
            assertEquals(ChallengeType.Requirement.NONE, generic.type().requirement());
            assertDistinctKeys(quest.with(generic));
        }
    }

    @Test
    void rerollRepeatsATargetOnlyWhenTheTierHasNoOtherSpare() {
        ChallengeTemplate shared = t("m_ores", ChallengeType.MINE_BLOCK, "#c:ores", "medium", 1000);
        ChallengeTemplate different = t("m_coal", ChallengeType.OBTAIN_ITEM, "minecraft:coal", "medium", 1);
        List<ChallengeTemplate> onDay = List.of(
                t("m_time", ChallengeType.ACTIVE_TIME, "*", "medium", 1),
                t("m_kill", ChallengeType.KILL_MOB, "*", "medium", 1),
                t("h_ores", ChallengeType.MINE_BLOCK, "#c:ores", "hard", 1),
                t("m_craft", ChallengeType.CRAFT_ITEM, "*", "medium", 1));
        ChallengeTemplate otherTier = t("e_dirt", ChallengeType.MINE_BLOCK, "minecraft:dirt", "expert", 1000);
        List<ChallengeTemplate> scarce = new ArrayList<>(onDay);
        scarce.addAll(List.of(shared, otherTier));
        List<ChallengeTemplate> ample = new ArrayList<>(scarce);
        ample.add(different);
        ConfiguredDailyPlanner fallback = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, scarce));
        ConfiguredDailyPlanner distinct = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, ample));
        DailyDay day = dayOf(from(0, onDay.get(0), false), from(1, onDay.get(1), false),
                from(2, onDay.get(2), false), from(3, onDay.get(3), true));
        for (int salt = 0; salt < 100; salt++) {
            for (int slot : List.of(0, 1)) {
                assertEquals("m_ores", fallback.tryReroll(day, slot, NONE, rng(salt)).orElseThrow().templateId());
                assertEquals("m_coal", distinct.tryReroll(day, slot, NONE, rng(salt)).orElseThrow().templateId());
            }
            assertEquals("e_dirt", fallback.tryReroll(day, 3, NONE, rng(salt)).orElseThrow().templateId());
            assertEquals("m_coal", distinct.tryReroll(day, 3, NONE, rng(salt)).orElseThrow().templateId());
        }
    }

    private static void assertBonusReroll(String expected, DailyContext context, ChallengeTemplate... spares) {
        List<ChallengeTemplate> templates = new ArrayList<>(List.of(
                t("m_time", ChallengeType.ACTIVE_TIME, "*", "medium", 1),
                t("h_kill", ChallengeType.KILL_MOB, "*", "hard", 1),
                t("e_craft", ChallengeType.CRAFT_ITEM, "*", "expert", 1),
                t("m_ores", ChallengeType.MINE_BLOCK, "#c:ores", "medium", 1)));
        DailyDay day = dayOf(from(0, templates.get(0), false), from(1, templates.get(1), false),
                from(2, templates.get(2), false), from(3, templates.get(3), true));
        templates.addAll(List.of(spares));
        BetterLevelingConfig config = withDaily(3, 0, 7, 11, templates, Map.of(
                "medium", new DailyConfig.Reward(50, 500), "hard", new DailyConfig.Reward(90, 900),
                "expert", new DailyConfig.Reward(160, 1600)));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(config);
        for (int salt = 0; salt < 50; salt++) {
            DailyAssignment next = planner.tryReroll(day, 3, context, rng(salt)).orElseThrow();
            assertEquals(expected, next.templateId());
            assertEquals(3, next.slot());
            assertTrue(next.bonus());
            assertEquals(config.xp().dailyBonusXp(), next.xpReward());
            assertEquals(11, next.coinReward());
        }
    }

    @Test
    void genericBonusRerollPrefersVanillaThenCobblemonThenAnotherTierThenADuplicate() {
        DailyContext cobblemon = new DailyContext(true, false, List.of());
        ChallengeTemplate duplicate = t("m_kill", ChallengeType.KILL_MOB, "*", "medium", 1000);
        ChallengeTemplate otherTier = t("h_coal", ChallengeType.OBTAIN_ITEM, "minecraft:coal", "hard", 100);
        ChallengeTemplate otherTierCatch = t("e_catch", ChallengeType.CATCH_POKEMON, "*", "expert", 100);
        ChallengeTemplate sameTierCatch = t("m_fire", ChallengeType.CATCH_TYPE, "fire", "medium", 10);
        ChallengeTemplate vanilla = t("m_dirt", ChallengeType.MINE_BLOCK, "minecraft:dirt", "medium", 1);
        ChallengeTemplate late = new ChallengeTemplate("m_late", ChallengeType.MINE_BLOCK, "minecraft:dirt", 10, 1,
                "Late", "medium", 50, 100);

        assertBonusReroll("m_kill", cobblemon, duplicate);
        assertBonusReroll("h_coal", cobblemon, duplicate, otherTier);
        assertBonusReroll("e_catch", cobblemon, duplicate, otherTierCatch);
        assertBonusReroll("m_kill", NONE, duplicate, otherTierCatch);
        assertBonusReroll("m_fire", cobblemon, duplicate, otherTier, otherTierCatch, sameTierCatch);
        assertBonusReroll("h_coal", NONE, duplicate, otherTier, otherTierCatch, sameTierCatch);
        assertBonusReroll("m_dirt", cobblemon, duplicate, otherTier, otherTierCatch, sameTierCatch, vanilla);
        assertBonusReroll("m_fire", cobblemon.withLevel(49), duplicate, otherTier, sameTierCatch, late);
        assertBonusReroll("m_late", cobblemon.withLevel(50), duplicate, otherTier, sameTierCatch, late);
    }

    @Test
    void newGenericBonusTakesVanillaOfAnyTierThenCobblemonThenADuplicate() {
        DailyContext cobblemon = new DailyContext(true, false, List.of());
        ChallengeTemplate time = t("m_time", ChallengeType.ACTIVE_TIME, "*", "medium", 1);
        ChallengeTemplate repeated = t("e_time", ChallengeType.ACTIVE_TIME, "*", "expert", 1000);
        ChallengeTemplate caught = t("h_catch", ChallengeType.CATCH_POKEMON, "*", "hard", 1000);
        ChallengeTemplate coal = t("e_coal", ChallengeType.OBTAIN_ITEM, "minecraft:coal", "expert", 1);
        ConfiguredDailyPlanner vanilla = new ConfiguredDailyPlanner(withDaily(1, 0, 0, 0,
                List.of(time, repeated, caught, coal)));
        ConfiguredDailyPlanner scarce = new ConfiguredDailyPlanner(withDaily(1, 0, 0, 0,
                List.of(time, repeated, caught)));
        DailyDay day = dayOf(from(0, time, false));
        for (int salt = 0; salt < 50; salt++) {
            assertEquals(List.of("m_time", "e_coal"), ids(vanilla.generate(P, DAY, cobblemon, rng(salt))));
            assertEquals(List.of("m_time", "h_catch"), ids(scarce.generate(P, DAY, cobblemon, rng(salt))));
            assertEquals(List.of("m_time", "e_time"), ids(scarce.generate(P, DAY, NONE, rng(salt))));
            assertEquals("e_coal", vanilla.bonus(day, cobblemon, rng(salt)).templateId());
            assertEquals("h_catch", scarce.bonus(day, cobblemon, rng(salt)).templateId());
            assertEquals("e_time", scarce.bonus(day, NONE, rng(salt)).templateId());
        }
    }

    @Test
    void legacyTemplatesWithoutTiersPayTheFlatReward() {
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 7, 11, FOUR_GENERIC));
        DailyDay day = planner.generate(P, DAY, NONE, rng(0));
        assertEquals(3, regular(day).size());
        for (DailyAssignment a : regular(day)) {
            assertEquals(DEFAULTS.xp().dailyChallengeXp(), a.xpReward());
            assertEquals(7, a.coinReward());
        }
        assertEquals(11, bonuses(day).get(0).coinReward());
    }

    @Test
    void levelBandsLimitPicksAndTheGenericBonus() {
        List<ChallengeTemplate> templates = List.of(t("low1", "medium", 1, 19), t("low2", "medium", 1, 19),
                t("high1", "medium", 20, 100), t("high2", "medium", 20, 100));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(1, 0, 0, 0, templates));
        for (int salt = 0; salt < 100; salt++) {
            assertEquals(Set.of("low1", "low2"), Set.copyOf(ids(planner.generate(P, DAY, NONE, rng(salt)))));
            assertEquals(Set.of("low1", "low2"),
                    Set.copyOf(ids(planner.generate(P, DAY, NONE.withLevel(19), rng(salt)))));
            assertEquals(Set.of("high1", "high2"),
                    Set.copyOf(ids(planner.generate(P, DAY, NONE.withLevel(20), rng(salt)))));
        }
    }

    @Test
    void unresolvedTargetsAreDroppedWithAWarningAndTheDayShrinks() {
        List<ChallengeTemplate> templates = List.of(t("stone", ChallengeType.MINE_BLOCK, "minecraft:stone", 10, 1),
                t("time", ChallengeType.ACTIVE_TIME, "*", 30, 1),
                t("bad_block", ChallengeType.MINE_BLOCK, "gone:ore", 10, 50),
                t("bad_item", ChallengeType.OBTAIN_ITEM, "#gone:gems", 10, 50),
                t("bad_craft", ChallengeType.CRAFT_ITEM, "gone:gear", 10, 50),
                t("bad_mob", ChallengeType.KILL_MOB, "gone:beast", 10, 50));
        List<String> warnings = new ArrayList<>();
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, templates),
                (type, token) -> token.equals("minecraft:stone") ? Set.of(token) : Set.of(), warnings::add);
        for (int salt = 0; salt < 50; salt++) {
            DailyDay day = planner.generate(P, DAY, NONE, rng(salt));
            assertEquals(2, day.assignments().size());
            assertEquals(Set.of("stone", "time"), Set.copyOf(ids(day)));
            assertFalse(day.bonusPurchased());
            assertEquals(Optional.empty(), planner.tryReroll(day, 0, NONE, rng(salt)));
        }
        for (String token : List.of("gone:ore", "#gone:gems", "gone:gear", "gone:beast")) {
            assertTrue(warnings.stream().anyMatch(w -> w.contains(token)), token + " not in " + warnings);
        }
    }

    @Test
    void aListKeepsItsKnownTargetsAndWarnsAboutTheOthers() {
        List<ChallengeTemplate> templates = List.of(
                t("mixed", ChallengeType.MINE_BLOCK, "minecraft:stone,gone:ore", 10, 1),
                t("time", ChallengeType.ACTIVE_TIME, "*", 30, 1));
        List<String> warnings = new ArrayList<>();
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(1, 0, 0, 0, templates),
                (type, token) -> token.equals("minecraft:stone") ? Set.of(token) : Set.of(), warnings::add);
        DailyDay day = planner.generate(P, DAY, NONE, rng(0));
        assertEquals(Set.of("mixed", "time"), Set.copyOf(ids(day)));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("gone:ore"), warnings.get(0));
        DailyDay after = planner.apply(day, new GameplayEvent.BlockMined(P, "minecraft:stone")).day();
        assertEquals(1, after.assignments().stream().mapToInt(DailyAssignment::progress).sum());
    }

    @Test
    void lookupIsOnlyAskedForConcreteItemBlockAndMobTargets() {
        List<ChallengeTemplate> templates = new ArrayList<>(FOUR_GENERIC);
        templates.add(t("pikachu", ChallengeType.CATCH_POKEMON, "cobblemon:pikachu", 1, 1));
        templates.add(t("fire", ChallengeType.CATCH_TYPE, "fire", 1, 1));
        templates.add(t("logs", ChallengeType.MINE_BLOCK, "#minecraft:logs", 1, 1));
        Set<String> asked = new HashSet<>();
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, templates),
                (type, token) -> {
                    asked.add(type + " " + token);
                    return Set.of("minecraft:oak_log");
                }, w -> { });
        planner.generate(P, DAY, ALL, rng(0));
        assertEquals(Set.of("MINE_BLOCK #minecraft:logs"), asked);
    }

    @Test
    void tagAndListTargetsMatchEveryResolvedId() {
        Map<String, Set<String>> registry = Map.of(
                "CRAFT_ITEM #minecraft:planks", Set.of("minecraft:oak_planks", "minecraft:birch_planks"),
                "OBTAIN_ITEM minecraft:coal", Set.of("minecraft:coal"),
                "OBTAIN_ITEM #c:gems", Set.of("minecraft:diamond"),
                "MINE_BLOCK #minecraft:logs", Set.of("minecraft:oak_log"),
                "KILL_MOB #minecraft:skeletons", Set.of("minecraft:skeleton", "minecraft:stray"),
                "KILL_MOB minecraft:cow", Set.of("minecraft:cow"));
        List<ChallengeTemplate> templates = List.of(
                t("craft", ChallengeType.CRAFT_ITEM, "#minecraft:planks", 50, 1),
                t("obtain", ChallengeType.OBTAIN_ITEM, "minecraft:coal, #c:gems", 50, 1),
                t("mine", ChallengeType.MINE_BLOCK, "#minecraft:logs", 50, 1),
                t("kill", ChallengeType.KILL_MOB, "#minecraft:skeletons,minecraft:cow", 50, 1),
                t("kill_any", ChallengeType.KILL_MOB, "*", 50, 1));
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(4, 0, 0, 0, templates),
                (type, token) -> registry.getOrDefault(type + " " + token, Set.of()), w -> { });
        DailyDay day = dayOf(from(0, templates.get(0), false), from(1, templates.get(1), false),
                from(2, templates.get(2), false), from(3, templates.get(3), false), from(4, templates.get(4), false));
        List<GameplayEvent> events = List.of(new GameplayEvent.ItemCrafted(P, "minecraft:birch_planks", 4),
                new GameplayEvent.ItemCrafted(P, "minecraft:stick", 9),
                new GameplayEvent.ItemObtained(P, "minecraft:coal", 2),
                new GameplayEvent.ItemObtained(P, "minecraft:diamond", 3),
                new GameplayEvent.ItemObtained(P, "minecraft:dirt", 9),
                new GameplayEvent.BlockMined(P, "minecraft:oak_log"),
                new GameplayEvent.BlockMined(P, "minecraft:stone"),
                new GameplayEvent.MobKilled(P, "minecraft:stray", true),
                new GameplayEvent.MobKilled(P, "minecraft:cow", false),
                new GameplayEvent.MobKilled(P, "minecraft:zombie", true),
                new GameplayEvent.MobKilled(P, "minecraft:pig", false));
        for (GameplayEvent event : events) {
            day = planner.apply(day, event).day();
        }
        assertEquals(List.of(4, 5, 1, 2, 2), progress(day));
    }

    private static List<Integer> progress(DailyDay day) {
        return day.assignments().stream().map(DailyAssignment::progress).toList();
    }
}
