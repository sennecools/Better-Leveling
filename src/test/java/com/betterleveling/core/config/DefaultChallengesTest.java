package com.betterleveling.core.config;

import com.betterleveling.core.daily.ChallengeType;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultChallengesTest {

    private static final List<String> TIERS = List.of("medium", "hard", "expert");
    private static final List<ChallengeTemplate> POOL = DefaultChallenges.templates();

    private static List<Integer> levels() {
        int max = BetterLevelingConfig.defaults().progression().maxLevel();
        return IntStream.concat(IntStream.rangeClosed(1, max), IntStream.of(Integer.MAX_VALUE)).boxed().toList();
    }

    private static List<ChallengeTemplate> eligible(String tier, int level) {
        return POOL.stream().filter(t -> t.tier().equals(tier) && t.eligibleAt(level)).toList();
    }

    private static List<ChallengeTemplate> generic(String tier, int level) {
        return eligible(tier, level).stream()
                .filter(t -> t.type().requirement() == ChallengeType.Requirement.NONE).toList();
    }

    @Test
    void everyLevelHasEnoughGenericChoicesPerTierWithoutIntegrations() {
        DailyConfig daily = DailyConfig.defaults();
        int bonus = 1;
        int needed = daily.picksPerDay() + daily.totalRerollsPerDay() + bonus;
        for (int level : levels()) {
            for (String tier : TIERS) {
                int choices = generic(tier, level).size();
                assertTrue(choices >= needed, tier + " at level " + level + ": " + choices + " < " + needed);
            }
        }
    }

    @Test
    void everyLevelMixesAllGenericTypesPerTier() {
        Set<ChallengeType> expected = Stream.of(ChallengeType.values())
                .filter(type -> type.requirement() == ChallengeType.Requirement.NONE).collect(Collectors.toSet());
        for (int level : levels()) {
            for (String tier : TIERS) {
                Set<ChallengeType> types = generic(tier, level).stream().map(ChallengeTemplate::type)
                        .collect(Collectors.toSet());
                assertEquals(expected, types, tier + " at level " + level);
            }
        }
    }

    @Test
    void noLevelOffersTheSameGoalTwiceInOneTier() {
        for (int level : levels()) {
            for (String tier : TIERS) {
                Set<String> goals = new HashSet<>();
                for (ChallengeTemplate t : eligible(tier, level)) {
                    assertTrue(goals.add(t.type() + " " + t.target()), t.id() + " repeats a goal at level " + level);
                }
            }
        }
    }

    @Test
    void higherTiersAskMoreForTheSameGoal() {
        for (int level : levels()) {
            for (int i = 1; i < TIERS.size(); i++) {
                for (ChallengeTemplate harder : eligible(TIERS.get(i), level)) {
                    TIERS.subList(0, i).stream().flatMap(tier -> eligible(tier, level).stream())
                            .filter(t -> t.type() == harder.type() && t.target().equals(harder.target()))
                            .forEach(t -> assertTrue(harder.amount() > t.amount(), harder.id() + " vs " + t.id()));
                }
            }
        }
    }

    @Test
    void genericTargetsAreVanilla() {
        POOL.stream().filter(t -> t.type().requirement() == ChallengeType.Requirement.NONE)
                .filter(t -> !t.target().equals("*"))
                .flatMap(t -> Stream.of(t.target().split(",")))
                .forEach(target -> assertTrue(target.startsWith("minecraft:"), target));
    }

    @Test
    void descriptionsNameTheAmount() {
        for (ChallengeTemplate t : POOL) {
            assertTrue(t.amount() == 1 || t.description().contains(" " + t.amount() + " "), t.id());
        }
    }

    @Test
    void cobblemonOffersEveryTypeInEveryTier() {
        Set<ChallengeType> expected = Stream.of(ChallengeType.values())
                .filter(type -> type.requirement() == ChallengeType.Requirement.COBBLEMON).collect(Collectors.toSet());
        for (String tier : TIERS) {
            assertEquals(expected, eligible(tier, 1).stream().map(ChallengeTemplate::type)
                    .filter(expected::contains).collect(Collectors.toSet()), tier);
        }
    }
}
