package com.betterleveling.storage;

import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.PerkGrantRecord;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.storage.PerkGrantRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

final class SqlitePerkGrantRepository implements PerkGrantRepository {

    private static final String COLUMNS = "player_uuid, admin_claim_chunks, admin_force_load_chunks, "
            + "level_claim_chunks, level_force_load_chunks, level_homes, written_claim_chunks, "
            + "written_force_load_chunks, prewrite_claim_chunks, prewrite_force_load_chunks, updated_at";

    private final SqliteTx tx;

    SqlitePerkGrantRepository(SqliteTx tx) {
        this.tx = tx;
    }

    @Override
    public Optional<PerkGrantRecord> find(UUID player) {
        Objects.requireNonNull(player, "player");
        return tx.sql().one("SELECT " + COLUMNS + " FROM perk_grants WHERE player_uuid = ?",
                row -> new PerkGrantRecord(Sql.uuid(row, "player_uuid"),
                        new ChunkExtras(row.getInt("admin_claim_chunks"), row.getInt("admin_force_load_chunks")),
                        new PerkTargets(row.getInt("level_claim_chunks"), row.getInt("level_force_load_chunks"),
                                row.getInt("level_homes")),
                        new ChunkExtras(row.getInt("written_claim_chunks"),
                                row.getInt("written_force_load_chunks")),
                        preWrite(row), row.getLong("updated_at")),
                player);
    }

    @Override
    public void upsert(PerkGrantRecord r) {
        tx.sql().update("INSERT INTO perk_grants (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT (player_uuid) DO UPDATE SET "
                        + "admin_claim_chunks = excluded.admin_claim_chunks, "
                        + "admin_force_load_chunks = excluded.admin_force_load_chunks, "
                        + "level_claim_chunks = excluded.level_claim_chunks, "
                        + "level_force_load_chunks = excluded.level_force_load_chunks, "
                        + "level_homes = excluded.level_homes, "
                        + "written_claim_chunks = excluded.written_claim_chunks, "
                        + "written_force_load_chunks = excluded.written_force_load_chunks, "
                        + "prewrite_claim_chunks = excluded.prewrite_claim_chunks, "
                        + "prewrite_force_load_chunks = excluded.prewrite_force_load_chunks, "
                        + "updated_at = excluded.updated_at",
                r.player(), r.adminExtras().claimChunks(), r.adminExtras().forceLoadChunks(),
                r.levelGrants().claimChunks(), r.levelGrants().forceLoadChunks(), r.levelGrants().homes(),
                r.written().claimChunks(), r.written().forceLoadChunks(),
                r.preWrite().map(ChunkExtras::claimChunks), r.preWrite().map(ChunkExtras::forceLoadChunks),
                r.updatedAt());
    }

    private static Optional<ChunkExtras> preWrite(ResultSet row) throws SQLException {
        int claims = row.getInt("prewrite_claim_chunks");
        if (row.wasNull()) {
            return Optional.empty();
        }
        return Optional.of(new ChunkExtras(claims, row.getInt("prewrite_force_load_chunks")));
    }
}
