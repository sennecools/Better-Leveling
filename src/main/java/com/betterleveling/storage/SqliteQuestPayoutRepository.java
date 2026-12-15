package com.betterleveling.storage;

import com.betterleveling.core.Checks;
import com.betterleveling.core.storage.QuestPayoutRepository;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

final class SqliteQuestPayoutRepository implements QuestPayoutRepository {

    private final SqliteTx tx;

    SqliteQuestPayoutRepository(SqliteTx tx) {
        this.tx = tx;
    }

    @Override
    public boolean insertIfAbsent(UUID player, String questId, int tier, long xp, LocalDate day, long paidAt) {
        Objects.requireNonNull(player, "player");
        Checks.notBlank(questId, "questId");
        Checks.nonNegative(xp, "xp");
        Objects.requireNonNull(day, "day");
        return tx.sql().update("INSERT INTO quest_payouts (player_uuid, quest_id, tier, xp, day, paid_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (player_uuid, quest_id) DO NOTHING",
                player, questId, tier, xp, day, paidAt) == 1;
    }

    @Override
    public boolean exists(UUID player, String questId) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(questId, "questId");
        return tx.sql().one("SELECT 1 FROM quest_payouts WHERE player_uuid = ? AND quest_id = ?",
                row -> Boolean.TRUE, player, questId).isPresent();
    }
}
