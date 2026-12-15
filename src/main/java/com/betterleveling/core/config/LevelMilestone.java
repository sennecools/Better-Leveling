package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

import java.util.List;

/** Rewards granted once when a player first reaches level; perk values are increments, not totals. */
public record LevelMilestone(int level, long coins, List<String> cosmeticIds, int claimChunks, int forceLoadChunks,
                             int homes) {

    public LevelMilestone {
        Checks.range(level, 2, Integer.MAX_VALUE, "level");
        Checks.nonNegative(coins, "coins");
        cosmeticIds = List.copyOf(cosmeticIds);
        cosmeticIds.forEach(id -> Checks.id(id, "cosmeticId"));
        Checks.unique(cosmeticIds, "cosmeticIds");
        Checks.nonNegative(claimChunks, "claimChunks");
        Checks.nonNegative(forceLoadChunks, "forceLoadChunks");
        Checks.nonNegative(homes, "homes");
    }
}
