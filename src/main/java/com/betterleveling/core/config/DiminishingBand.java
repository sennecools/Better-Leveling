package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

/** The next count unique quests of the day pay percent of their tier XP (floor). */
public record DiminishingBand(int count, int percent) {

    public DiminishingBand {
        Checks.positive(count, "count");
        Checks.range(percent, 0, 100, "percent");
    }
}
