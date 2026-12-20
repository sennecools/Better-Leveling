package com.betterleveling.core.progression;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** A player's committed XP ledger for one game day. */
public record DailyXpTotals(LocalDate day, Map<XpSource, SourceTotal> bySource) {

    public DailyXpTotals {
        Objects.requireNonNull(day, "day");
        bySource = Map.copyOf(bySource);
    }

    public static DailyXpTotals empty(LocalDate day) {
        return new DailyXpTotals(day, Map.of());
    }

    public SourceTotal get(XpSource source) {
        return bySource.getOrDefault(source, SourceTotal.ZERO);
    }

    /** Granted XP counted against the global daily cap (sources with {@link XpSource#globalCapped()}). */
    public long cappedTotal() {
        long sum = 0;
        for (Map.Entry<XpSource, SourceTotal> e : bySource.entrySet()) {
            if (e.getKey().globalCapped()) {
                sum = Math.addExact(sum, e.getValue().xp());
            }
        }
        return sum;
    }

    public DailyXpTotals plus(XpSource source, long xp, int events) {
        EnumMap<XpSource, SourceTotal> next = new EnumMap<>(XpSource.class);
        next.putAll(bySource);
        next.put(source, get(source).plus(xp, events));
        return new DailyXpTotals(day, next);
    }
}
