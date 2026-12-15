package com.betterleveling.integration.economy;

import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.economy.CoinResult;
import com.simpleeconomy.api.SimpleEconomyAPI;
import com.simpleeconomy.api.TransactionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/** SimpleEconomy-backed coins; constructed only when ModList has "simpleeconomy" (CONTRACTS.md 9, 13.3). */
public final class SimpleEconomyCoinGateway implements CoinGateway {

    private static final Logger LOG = LoggerFactory.getLogger(SimpleEconomyCoinGateway.class);

    private final Supplier<Optional<SimpleEconomyAPI>> api;

    public SimpleEconomyCoinGateway() {
        this(SimpleEconomyAPI::getIfAvailable);
    }

    SimpleEconomyCoinGateway(Supplier<Optional<SimpleEconomyAPI>> api) {
        this.api = Objects.requireNonNull(api, "api");
    }

    @Override
    public CompletableFuture<CoinResult> deposit(UUID player, long amount, String reason, String idempotencyKey) {
        return call("deposit", idempotencyKey, economy -> economy.deposit(player, amount, reason, idempotencyKey));
    }

    @Override
    public CompletableFuture<CoinResult> withdraw(UUID player, long amount, String reason, String idempotencyKey) {
        return call("withdraw", idempotencyKey, economy -> economy.withdraw(player, amount, reason, idempotencyKey));
    }

    @Override
    public String format(long amount) {
        Optional<SimpleEconomyAPI> economy = api.get();
        if (economy.isPresent()) {
            try {
                return economy.get().format(amount);
            } catch (RuntimeException e) {
                LOG.warn("SimpleEconomy format failed", e);
            }
        }
        return Long.toString(amount);
    }

    private CompletableFuture<CoinResult> call(String operation, String key,
                                               Function<SimpleEconomyAPI, CompletableFuture<TransactionResult>> request) {
        Optional<SimpleEconomyAPI> economy = api.get();
        if (economy.isEmpty()) {
            return CompletableFuture.completedFuture(CoinResult.UNAVAILABLE);
        }
        CompletableFuture<TransactionResult> future;
        try {
            future = request.apply(economy.get());
        } catch (RuntimeException e) {
            LOG.error("SimpleEconomy {} {} threw", operation, key, e);
            return CompletableFuture.completedFuture(CoinResult.FAILED);
        }
        return future.handle((result, error) -> {
            if (error != null || result == null) {
                LOG.error("SimpleEconomy {} {} failed", operation, key, error);
                return CoinResult.FAILED;
            }
            CoinResult mapped = map(result.status());
            if (mapped == CoinResult.FAILED) {
                LOG.error("SimpleEconomy {} {} returned FAILED", operation, key);
            }
            return mapped;
        });
    }

    static CoinResult map(TransactionResult.Status status) {
        return switch (status) {
            case SUCCESS -> CoinResult.SUCCESS;
            case INSUFFICIENT_FUNDS, ACCOUNT_NOT_FOUND -> CoinResult.INSUFFICIENT_FUNDS;
            case INVALID_AMOUNT, INVALID_REQUEST, LIMIT_EXCEEDED, IDEMPOTENCY_CONFLICT -> CoinResult.REJECTED;
            case BUSY -> CoinResult.BUSY;
            case UNAVAILABLE -> CoinResult.UNAVAILABLE;
            case FAILED -> CoinResult.FAILED;
        };
    }
}
