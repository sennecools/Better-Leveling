package com.betterleveling.core.economy;

import com.betterleveling.core.Checks;

import java.util.Objects;
import java.util.UUID;

/** Row of coin_transactions: our outbox/journal for every SimpleEconomy call; key is the idempotency key. */
public record CoinTransaction(String key, UUID player, CoinPurpose purpose, String target, long amount,
                              CoinTxStatus status, int attempts, long createdAt, long updatedAt) {

    public CoinTransaction {
        CoinKeys.validate(key);
        Checks.uuid(player, "player");
        Objects.requireNonNull(purpose, "purpose");
        Checks.notBlank(target, "target");
        Checks.positive(amount, "amount");
        Objects.requireNonNull(status, "status");
        Checks.nonNegative(attempts, "attempts");
    }

    public static CoinTransaction pending(String key, UUID player, CoinPurpose purpose, String target, long amount,
                                          long now) {
        return new CoinTransaction(key, player, purpose, target, amount, CoinTxStatus.PENDING, 0, now, now);
    }

    public CoinDirection direction() {
        return purpose.direction();
    }

    public CoinTransaction withStatus(CoinTxStatus next, long now) {
        return new CoinTransaction(key, player, purpose, target, amount, next, attempts, createdAt, now);
    }

    public CoinTransaction withAttempt(long now) {
        return new CoinTransaction(key, player, purpose, target, amount, status, attempts + 1, createdAt, now);
    }
}
