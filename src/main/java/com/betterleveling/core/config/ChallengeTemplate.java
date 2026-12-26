package com.betterleveling.core.config;

import com.betterleveling.core.Checks;
import com.betterleveling.core.daily.ChallengeType;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A configurable daily challenge; COMPLETE_QUEST is generated from the quest frontier, never templated. */
public record ChallengeTemplate(String id, ChallengeType type, String target, int amount, int weight,
                                String description, String tier, Integer minLevel, Integer maxLevel) {

    static final String DEFAULT_TIER = "medium";
    private static final List<String> TIERS = List.of(DEFAULT_TIER, "hard", "expert");

    public ChallengeTemplate {
        Checks.id(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(target, "target");
        Checks.positive(amount, "amount");
        Checks.positive(weight, "weight");
        Checks.notBlank(description, "description");
        tier = tier == null ? DEFAULT_TIER : checkTier(tier);
        minLevel = minLevel == null ? 1 : Checks.positive(minLevel.intValue(), "minLevel");
        maxLevel = maxLevel == null ? Integer.MAX_VALUE : maxLevel;
        if (maxLevel < minLevel) {
            throw new IllegalArgumentException("maxLevel must be at least minLevel " + minLevel + ": " + maxLevel);
        }
        switch (type) {
            case CRAFT_ITEM, OBTAIN_ITEM, MINE_BLOCK, KILL_MOB -> target = canonicalTargets(target);
            case CATCH_POKEMON -> Checks.target(target, "target");
            case CATCH_TYPE -> Checks.id(target, "target");
            case ACTIVE_TIME, DEFEAT_WILD, DEFEAT_NPC, EVOLVE_POKEMON, HATCH_EGG -> {
                if (!"*".equals(target)) {
                    throw new IllegalArgumentException(type + " target must be *");
                }
            }
            case COMPLETE_QUEST -> throw new IllegalArgumentException("COMPLETE_QUEST cannot be templated");
        }
    }

    public ChallengeTemplate(String id, ChallengeType type, String target, int amount, int weight,
                             String description) {
        this(id, type, target, amount, weight, description, null, null, null);
    }

    public boolean eligibleAt(int level) {
        return level >= minLevel && level <= maxLevel;
    }

    static String checkTier(String tier) {
        if (!TIERS.contains(tier)) {
            throw new IllegalArgumentException("tier must be one of " + TIERS + ": " + tier);
        }
        return tier;
    }

    private static String canonicalTargets(String target) {
        if ("*".equals(target.strip())) {
            return "*";
        }
        return Stream.of(target.split(",", -1)).map(ChallengeTemplate::idOrTag).collect(Collectors.joining(","));
    }

    private static String idOrTag(String raw) {
        String entry = raw.strip();
        Checks.resourceId(entry.startsWith("#") ? entry.substring(1) : entry, "target");
        return entry;
    }
}
