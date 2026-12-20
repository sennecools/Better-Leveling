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

    /** Whether this source draws from the shared global daily cap (daily challenge payouts are exempt). */
    public boolean globalCapped() {
        return capped() && this != DAILY_CHALLENGE && this != DAILY_BONUS;
    }
}
