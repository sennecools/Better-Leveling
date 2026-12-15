package com.betterleveling.core.testkit;

import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.economy.CoinResult;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Idempotent like SimpleEconomy: a key that once succeeded replays SUCCESS without moving coins again. */
public final class FakeCoinGateway implements CoinGateway {

    public record Call(String kind, UUID player, long amount, String key) {
    }

    private final Map<UUID, Long> balances = new HashMap<>();
    private final Map<String, CoinResult> succeededKeys = new HashMap<>();
    private final Deque<CoinResult> scripted = new ArrayDeque<>();
    private final List<Call> calls = new ArrayList<>();

    public FakeCoinGateway balance(UUID player, long amount) {
        balances.put(player, amount);
        return this;
    }

    public long balance(UUID player) {
        return balances.getOrDefault(player, 0L);
    }

    /** The next calls return these results without touching balances (unless SUCCESS). */
    public FakeCoinGateway script(CoinResult... results) {
        scripted.addAll(List.of(results));
        return this;
    }

    public List<Call> calls() {
        return List.copyOf(calls);
    }

    @Override
    public CompletableFuture<CoinResult> deposit(UUID player, long amount, String reason, String key) {
        calls.add(new Call("deposit", player, amount, key));
        return CompletableFuture.completedFuture(apply(player, amount, key));
    }

    @Override
    public CompletableFuture<CoinResult> withdraw(UUID player, long amount, String reason, String key) {
        calls.add(new Call("withdraw", player, amount, key));
        if (!succeededKeys.containsKey(key) && scripted.isEmpty() && balance(player) < amount) {
            return CompletableFuture.completedFuture(CoinResult.INSUFFICIENT_FUNDS);
        }
        return CompletableFuture.completedFuture(apply(player, -amount, key));
    }

    private CoinResult apply(UUID player, long delta, String key) {
        if (succeededKeys.containsKey(key)) {
            return CoinResult.SUCCESS;
        }
        CoinResult result = scripted.isEmpty() ? CoinResult.SUCCESS : scripted.poll();
        if (result == CoinResult.SUCCESS) {
            balances.merge(player, delta, Long::sum);
            succeededKeys.put(key, result);
        }
        return result;
    }

    @Override
    public String format(long amount) {
        return amount + " coins";
    }
}
