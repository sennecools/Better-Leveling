package com.betterleveling.core.progression;

import com.betterleveling.core.Checks;

/** Level and XP into that level; xp is 0 at max level. */
public record LevelProgress(int level, long xp) {

    public LevelProgress {
        Checks.positive(level, "level");
        Checks.nonNegative(xp, "xp");
    }
}
