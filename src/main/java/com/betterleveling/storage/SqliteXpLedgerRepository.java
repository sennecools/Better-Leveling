package com.betterleveling.storage;

import com.betterleveling.core.Checks;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.SourceTotal;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.storage.XpLedgerRepository;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

final class SqliteXpLedgerRepository implements XpLedgerRepository {

    private final SqliteTx tx;

    SqliteXpLedgerRepository(SqliteTx tx) {
        this.tx = tx;
    }

    @Override
    public DailyXpTotals totals(UUID player, LocalDate day) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(day, "day");
        Map<XpSource, SourceTotal> bySource = new EnumMap<>(XpSource.class);
        tx.sql().list("SELECT source, xp, events FROM xp_daily_ledger WHERE player_uuid = ? AND day = ?",
                        row -> Map.entry(Sql.enumValue(row, "source", XpSource.class),
                                new SourceTotal(row.getLong("xp"), row.getInt("events"))),
                        player, day)
                .forEach(e -> bySource.put(e.getKey(), e.getValue()));
        return new DailyXpTotals(day, bySource);
    }

    @Override
    public void add(UUID player, LocalDate day, XpSource source, long xp, int events) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(source, "source");
        Checks.nonNegative(xp, "xp");
        Checks.nonNegative(events, "events");
        tx.sql().update("INSERT INTO xp_daily_ledger (player_uuid, day, source, xp, events) VALUES (?, ?, ?, ?, ?) "
                        + "ON CONFLICT (player_uuid, day, source) DO UPDATE SET xp = xp + excluded.xp, "
                        + "events = events + excluded.events",
                player, day, source, xp, events);
    }

    @Override
    public int loginStreak(UUID player, LocalDate today) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(today, "today");
        List<LocalDate> days = tx.sql().list("SELECT day FROM xp_daily_ledger "
                        + "WHERE player_uuid = ? AND source = ? AND events > 0 AND day <= ? ORDER BY day DESC",
                row -> Sql.date(row, "day"), player, XpSource.LOGIN, today);
        return countStreak(days, today);
    }

    static int countStreak(List<LocalDate> descendingDays, LocalDate today) {
        if (descendingDays.isEmpty() || descendingDays.getFirst().isBefore(today.minusDays(1))) {
            return 0;
        }
        int streak = 0;
        LocalDate expected = descendingDays.getFirst();
        for (LocalDate day : descendingDays) {
            if (day.isAfter(expected)) {
                continue;
            }
            if (!day.equals(expected)) {
                break;
            }
            streak++;
            expected = expected.minusDays(1);
        }
        return streak;
    }

    @Override
    public int deleteBefore(LocalDate cutoff) {
        Objects.requireNonNull(cutoff, "cutoff");
        return tx.sql().update("DELETE FROM xp_daily_ledger WHERE day < ?", cutoff);
    }
}
