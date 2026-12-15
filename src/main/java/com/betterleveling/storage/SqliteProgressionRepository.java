package com.betterleveling.storage;

import com.betterleveling.core.progression.ProgressionRecord;
import com.betterleveling.core.storage.ProgressionRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

final class SqliteProgressionRepository implements ProgressionRepository {

    private static final String COLUMNS =
            "player_uuid, last_known_name, level, xp, total_xp, created_at, updated_at";

    private final SqliteTx tx;

    SqliteProgressionRepository(SqliteTx tx) {
        this.tx = tx;
    }

    @Override
    public Optional<ProgressionRecord> find(UUID player) {
        Objects.requireNonNull(player, "player");
        return tx.sql().one("SELECT " + COLUMNS + " FROM player_progression WHERE player_uuid = ?",
                SqliteProgressionRepository::map, player);
    }

    @Override
    public List<ProgressionRecord> all() {
        return List.copyOf(tx.sql().list("SELECT " + COLUMNS + " FROM player_progression ORDER BY player_uuid",
                SqliteProgressionRepository::map));
    }

    @Override
    public void upsert(ProgressionRecord r) {
        tx.sql().update("INSERT INTO player_progression (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT (player_uuid) DO UPDATE SET last_known_name = excluded.last_known_name, "
                        + "level = excluded.level, xp = excluded.xp, total_xp = excluded.total_xp, "
                        + "created_at = excluded.created_at, updated_at = excluded.updated_at",
                r.player(), r.lastKnownName(), r.level(), r.xp(), r.totalXp(), r.createdAt(), r.updatedAt());
    }

    private static ProgressionRecord map(ResultSet row) throws SQLException {
        return new ProgressionRecord(Sql.uuid(row, "player_uuid"), row.getString("last_known_name"),
                row.getInt("level"), row.getLong("xp"), row.getLong("total_xp"), row.getLong("created_at"),
                row.getLong("updated_at"));
    }
}
