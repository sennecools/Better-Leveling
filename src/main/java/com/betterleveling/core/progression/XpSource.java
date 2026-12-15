package com.betterleveling.core.progression;

/** Persisted by name in xp_daily_ledger.source; append only. ADMIN bypasses every cap and the global total. */
public enum XpSource {
    LOGIN,
    ACTIVE_TIME,
    QUEST,
    DAILY_CHALLENGE,
    DAILY_BONUS,
    MINING,
    COMBAT,
    COBBLEMON,
    ADMIN;

    public boolean capped() {
        return this != ADMIN;
    }
}
