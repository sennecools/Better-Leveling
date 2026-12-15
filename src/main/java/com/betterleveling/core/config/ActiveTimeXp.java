package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

/** A player is AFK after afkTimeoutSeconds without movement, rotation or interaction. */
public record ActiveTimeXp(int intervalMinutes, long xpPerInterval, int afkTimeoutSeconds) {

    public ActiveTimeXp {
        Checks.range(intervalMinutes, 1, 60, "intervalMinutes");
        Checks.nonNegative(xpPerInterval, "xpPerInterval");
        Checks.range(afkTimeoutSeconds, 30, 3600, "afkTimeoutSeconds");
    }

    public static ActiveTimeXp defaults() {
        return new ActiveTimeXp(5, 5, 180);
    }
}
