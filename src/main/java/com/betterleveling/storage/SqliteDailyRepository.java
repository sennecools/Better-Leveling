package com.betterleveling.storage;

import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.storage.DailyRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

final class SqliteDailyRepository implements DailyRepository {

    private static final String ASSIGNMENT_COLUMNS = "slot, template_id, type, target, description, required, "
            + "progress, bonus, xp_reward, coin_reward, paid";

    private final SqliteTx tx;

    SqliteDailyRepository(SqliteTx tx) {
        this.tx = tx;
    }

    @Override
    public Optional<DailyDay> find(UUID player, LocalDate day) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(day, "day");
        Sql sql = tx.sql();
        Optional<Integer> rerolls = sql.one("SELECT rerolls_used FROM daily_days WHERE player_uuid = ? AND day = ?",
                row -> row.getInt("rerolls_used"), player, day);
        if (rerolls.isEmpty()) {
            return Optional.empty();
        }
        List<DailyAssignment> assignments = sql.list("SELECT " + ASSIGNMENT_COLUMNS
                        + " FROM daily_assignments WHERE player_uuid = ? AND day = ? ORDER BY slot",
                row -> new DailyAssignment(row.getInt("slot"), row.getString("template_id"),
                        Sql.enumValue(row, "type", ChallengeType.class), row.getString("target"),
                        row.getString("description"), row.getInt("required"), row.getInt("progress"),
                        Sql.bool(row, "bonus"), row.getLong("xp_reward"), row.getLong("coin_reward"),
                        Sql.bool(row, "paid")),
                player, day);
        boolean bonusPurchased = assignments.stream().anyMatch(DailyAssignment::bonus);
        return Optional.of(new DailyDay(player, day, rerolls.get(), bonusPurchased, assignments));
    }

    @Override
    public void save(DailyDay day) {
        Sql sql = tx.sql();
        sql.update("INSERT INTO daily_days (player_uuid, day, rerolls_used) VALUES (?, ?, ?) "
                        + "ON CONFLICT (player_uuid, day) DO UPDATE SET rerolls_used = excluded.rerolls_used",
                day.player(), day.day(), day.rerollsUsed());
        sql.update("DELETE FROM daily_assignments WHERE player_uuid = ? AND day = ?", day.player(), day.day());
        for (DailyAssignment a : day.assignments()) {
            sql.update("INSERT INTO daily_assignments (player_uuid, day, " + ASSIGNMENT_COLUMNS
                            + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    day.player(), day.day(), a.slot(), a.templateId(), a.type(), a.target(), a.description(),
                    a.required(), a.progress(), a.bonus(), a.xpReward(), a.coinReward(), a.paid());
        }
    }

    @Override
    public boolean delete(UUID player, LocalDate day) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(day, "day");
        return tx.sql().update("DELETE FROM daily_days WHERE player_uuid = ? AND day = ?", player, day) > 0;
    }

    @Override
    public int deleteBefore(LocalDate cutoff) {
        Objects.requireNonNull(cutoff, "cutoff");
        return tx.sql().update("DELETE FROM daily_days WHERE day < ?", cutoff);
    }
}
