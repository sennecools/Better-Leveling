package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

/** Server-wide switches; per-player CosmeticToggles apply on top. */
public record PresentationConfig(boolean nameTags, boolean tabListNames, boolean joinLeaveMessages,
                                 boolean deathMessages, boolean levelUpTitle, boolean levelUpSound,
                                 boolean levelUpFireworks, boolean trails, int trailIntervalTicks,
                                 int trailViewDistance, int trailMaxPlayersPerTick, int actionBarAggregateTicks,
                                 boolean challengeBossBar) {

    public PresentationConfig {
        Checks.range(trailIntervalTicks, 5, 10, "trailIntervalTicks");
        Checks.range(trailViewDistance, 8, 128, "trailViewDistance");
        Checks.range(trailMaxPlayersPerTick, 1, 1000, "trailMaxPlayersPerTick");
        Checks.range(actionBarAggregateTicks, 1, 200, "actionBarAggregateTicks");
    }

    public static PresentationConfig defaults() {
        return new PresentationConfig(true, true, true, true, true, true, true, true, 5, 32, 20, 40, true);
    }
}
