package com.betterleveling.core.progression;

import com.betterleveling.core.Checks;

/** One ledger row: granted XP and number of claims evaluated (including claims granted 0). */
public record SourceTotal(long xp, int events) {

    public static final SourceTotal ZERO = new SourceTotal(0, 0);

    public SourceTotal {
        Checks.nonNegative(xp, "xp");
        Checks.nonNegative(events, "events");
    }

    public SourceTotal plus(long addXp, int addEvents) {
        return new SourceTotal(Math.addExact(xp, addXp), Math.addExact(events, addEvents));
    }
}
