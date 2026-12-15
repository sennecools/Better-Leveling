package com.betterleveling.core.economy;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Optional coin economy; futures complete on the main thread, never exceptionally. CONTRACTS.md 9. */
public interface CoinGateway {

    CompletableFuture<CoinResult> deposit(UUID player, long amount, String reason, String idempotencyKey);

    CompletableFuture<CoinResult> withdraw(UUID player, long amount, String reason, String idempotencyKey);

    /** Display text for minor units, e.g. "1,234.50 coins". */
    String format(long amount);

    static CoinGateway unavailable() {
        return new CoinGateway() {
            @Override
            public CompletableFuture<CoinResult> deposit(UUID player, long amount, String reason, String key) {
                return CompletableFuture.completedFuture(CoinResult.UNAVAILABLE);
            }

            @Override
            public CompletableFuture<CoinResult> withdraw(UUID player, long amount, String reason, String key) {
                return CompletableFuture.completedFuture(CoinResult.UNAVAILABLE);
            }

            @Override
            public String format(long amount) {
                return Long.toString(amount);
            }
        };
    }
}
