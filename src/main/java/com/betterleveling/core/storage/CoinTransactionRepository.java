package com.betterleveling.core.storage;

import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinTransaction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CoinTransactionRepository {

    Optional<CoinTransaction> find(String key);

    /** False when the key exists; nothing is written then. */
    boolean insertIfAbsent(CoinTransaction transaction);

    /** Replaces status, attempts and updatedAt of an existing key; StorageException(CONSTRAINT) when missing. */
    void update(CoinTransaction transaction);

    /** Every PENDING row ordered by createdAt, then key. */
    List<CoinTransaction> pending();

    /** Every row of the player with the purpose, ordered by createdAt, then key. */
    List<CoinTransaction> byPlayer(UUID player, CoinPurpose purpose);
}
