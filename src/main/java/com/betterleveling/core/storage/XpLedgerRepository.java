package com.betterleveling.core.storage;

import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.XpSource;

import java.time.LocalDate;
import java.util.UUID;

public interface XpLedgerRepository {

    DailyXpTotals totals(UUID player, LocalDate day);

    /** Increments the (player, day, source) row, creating it at zero first. */
    void add(UUID player, LocalDate day, XpSource source, long xp, int events);

    /** Consecutive LOGIN days ending today or yesterday, counting back from the latest login day. */
    int loginStreak(UUID player, LocalDate today);

    /** Deletes rows with day < cutoff; returns rows deleted. */
    int deleteBefore(LocalDate cutoff);
}
