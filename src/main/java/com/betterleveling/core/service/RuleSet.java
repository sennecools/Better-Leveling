package com.betterleveling.core.service;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.daily.DailyPlanner;
import com.betterleveling.core.progression.ProgressionRules;

import java.util.Objects;

/** Everything derived from one config load; swapped atomically on reload. Built only by the runtime lane. */
public record RuleSet(BetterLevelingConfig config, ProgressionRules progression, CosmeticCatalog cosmetics,
                      DailyPlanner dailies) {

    public RuleSet {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(progression, "progression");
        Objects.requireNonNull(cosmetics, "cosmetics");
        Objects.requireNonNull(dailies, "dailies");
    }
}
