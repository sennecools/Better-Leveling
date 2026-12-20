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
import java.util.HashSet;
import java.util.List;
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
        DailyConfig d = DEFAULTS.daily();
        DailyConfig daily = new DailyConfig(d.resetZone(), picks, d.rerollsPerDay(), d.freeRerollsPerDay(),
                d.rerollPrice(), d.bonusPrice(), challengeCoins, bonusCoins, questWeight, d.retentionDays(), templates);
        return new BetterLevelingConfig(DEFAULTS.configVersion(), DEFAULTS.progression(), DEFAULTS.xp(), daily,
                DEFAULTS.cosmetics(), DEFAULTS.presentation(), DEFAULTS.integrations(), DEFAULTS.storage());
    }

    private static ChallengeTemplate t(String id, ChallengeType type, String target, int amount, int weight) {
        return new ChallengeTemplate(id, type, target, amount, weight, "Do " + id);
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
            assertEquals(a.bonus() ? DEFAULTS.xp().dailyBonusXp() : DEFAULTS.xp().dailyChallengeXp(), a.xpReward());
            assertEquals(a.bonus() ? DEFAULTS.daily().bonusCoins() : DEFAULTS.daily().challengeCoins(),
                    a.coinReward());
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
                assertEquals(DEFAULTS.xp().dailyChallengeXp(), next.xpReward());
            }
        }
    }

    @Test
    void rerollOfRegularSlotFallsBackToAnotherGenericTemplate() {
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, FOUR_GENERIC));
        for (int salt = 0; salt < 100; salt++) {
            DailyDay day = planner.generate(P, DAY, NONE, rng(salt));
            assertEquals(4, day.assignments().size());
            String current = day.slot(1).orElseThrow().templateId();
            DailyAssignment next = planner.reroll(day, 1, NONE, rng(salt + 1));
            assertNotEquals(current, next.templateId());
            assertFalse(next.bonus());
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
        ConfiguredDailyPlanner planner = new ConfiguredDailyPlanner(withDaily(3, 0, 0, 0, FOUR_GENERIC));
        DailyDay day = planner.generate(P, DAY, NONE, rng(0));
        DailyAssignment current = bonuses(day).get(0);
        DailyAssignment next = planner.reroll(day, current.slot(), NONE, rng(1));
        assertTrue(next.bonus());
        assertNotEquals(current.templateId(), next.templateId());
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

    private static List<Integer> progress(DailyDay day) {
        return day.assignments().stream().map(DailyAssignment::progress).toList();
    }
}
