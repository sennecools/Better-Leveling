package com.betterleveling.storage;

import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.economy.CoinTxStatus;
import com.betterleveling.core.storage.CoinTransactionRepository;
import com.betterleveling.core.storage.StorageException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

final class SqliteCoinTransactionRepository implements CoinTransactionRepository {

    private static final String COLUMNS = "idempotency_key, player_uuid, purpose, target, amount, status, attempts, "
            + "created_at, updated_at";

    private final SqliteTx tx;

    SqliteCoinTransactionRepository(SqliteTx tx) {
        this.tx = tx;
    }

    @Override
    public Optional<CoinTransaction> find(String key) {
        Objects.requireNonNull(key, "key");
        return tx.sql().one("SELECT " + COLUMNS + " FROM coin_transactions WHERE idempotency_key = ?",
                SqliteCoinTransactionRepository::map, key);
    }

    @Override
    public boolean insertIfAbsent(CoinTransaction t) {
        return tx.sql().update("INSERT INTO coin_transactions (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT (idempotency_key) DO NOTHING",
                t.key(), t.player(), t.purpose(), t.target(), t.amount(), t.status(), t.attempts(), t.createdAt(),
                t.updatedAt()) == 1;
    }

    @Override
    public void update(CoinTransaction t) {
        int rows = tx.sql().update("UPDATE coin_transactions SET status = ?, attempts = ?, updated_at = ? "
                + "WHERE idempotency_key = ?", t.status(), t.attempts(), t.updatedAt(), t.key());
        if (rows != 1) {
            throw new StorageException(StorageException.Kind.CONSTRAINT, "unknown coin transaction " + t.key());
        }
    }

    @Override
    public List<CoinTransaction> pending() {
        return List.copyOf(tx.sql().list("SELECT " + COLUMNS + " FROM coin_transactions WHERE status = ? "
                + "ORDER BY created_at, idempotency_key", SqliteCoinTransactionRepository::map, CoinTxStatus.PENDING));
    }

    @Override
    public List<CoinTransaction> byPlayer(UUID player, CoinPurpose purpose) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(purpose, "purpose");
        return List.copyOf(tx.sql().list("SELECT " + COLUMNS + " FROM coin_transactions "
                        + "WHERE player_uuid = ? AND purpose = ? ORDER BY created_at, idempotency_key",
                SqliteCoinTransactionRepository::map, player, purpose));
    }

    private static CoinTransaction map(ResultSet row) throws SQLException {
        return new CoinTransaction(row.getString("idempotency_key"), Sql.uuid(row, "player_uuid"),
                Sql.enumValue(row, "purpose", CoinPurpose.class), row.getString("target"), row.getLong("amount"),
                Sql.enumValue(row, "status", CoinTxStatus.class), row.getInt("attempts"), row.getLong("created_at"),
                row.getLong("updated_at"));
    }
}
