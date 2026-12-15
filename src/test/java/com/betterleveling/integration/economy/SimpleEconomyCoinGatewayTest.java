package com.betterleveling.integration.economy;

import com.betterleveling.core.economy.CoinResult;
import com.simpleeconomy.api.AccountSnapshot;
import com.simpleeconomy.api.SimpleEconomyAPI;
import com.simpleeconomy.api.TransactionResult;
import com.simpleeconomy.api.TransactionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SimpleEconomyCoinGatewayTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private static final class FakeApi implements SimpleEconomyAPI {
        final List<String> calls = new ArrayList<>();
        CompletableFuture<TransactionResult> next;
        boolean throwing;

        @Override
        public long getBalance(UUID player) {
            return 0;
        }

        @Override
        public Optional<AccountSnapshot> getAccountSnapshot(UUID player) {
            return Optional.empty();
        }

        @Override
        public String format(long amount) {
            return amount + " c";
        }

        @Override
        public CompletableFuture<TransactionResult> deposit(UUID player, long amount, String reason, String key) {
            calls.add("deposit " + amount + " " + reason + " " + key);
            if (throwing) {
                throw new IllegalStateException("boom");
            }
            return next;
        }

        @Override
        public CompletableFuture<TransactionResult> withdraw(UUID player, long amount, String reason, String key) {
            calls.add("withdraw " + amount + " " + reason + " " + key);
            return next;
        }

        @Override
        public CompletableFuture<TransactionResult> transfer(UUID from, UUID to, long amount, String reason,
                                                             String key) {
            throw new UnsupportedOperationException();
        }
    }

    private static CompletableFuture<TransactionResult> success() {
        return CompletableFuture.completedFuture(new TransactionResult(TransactionResult.Status.SUCCESS,
                Optional.of(UUID.randomUUID()), TransactionType.DEPOSIT, 5, Map.of(P, 5L), true));
    }

    @Test
    void absentApiIsUnavailableAndFormatFallsBack() {
        SimpleEconomyCoinGateway gateway = new SimpleEconomyCoinGateway(Optional::empty);
        assertEquals(CoinResult.UNAVAILABLE, gateway.deposit(P, 5, "r", "k").join());
        assertEquals(CoinResult.UNAVAILABLE, gateway.withdraw(P, 5, "r", "k").join());
        assertEquals("1234", gateway.format(1234));
    }

    @Test
    void delegatesWithKeyAndMapsReplayedSuccess() {
        FakeApi api = new FakeApi();
        api.next = success();
        SimpleEconomyCoinGateway gateway = new SimpleEconomyCoinGateway(() -> Optional.of(api));
        assertEquals(CoinResult.SUCCESS, gateway.deposit(P, 5, "Better Leveling: refund", "betterleveling:x").join());
        assertEquals(CoinResult.SUCCESS, gateway.withdraw(P, 7, "Better Leveling: daily reroll", "betterleveling:y")
                .join());
        assertEquals(List.of("deposit 5 Better Leveling: refund betterleveling:x",
                "withdraw 7 Better Leveling: daily reroll betterleveling:y"), api.calls);
        assertEquals("9 c", gateway.format(9));
    }

    @Test
    void resolvesApiOnEveryCall() {
        FakeApi api = new FakeApi();
        api.next = success();
        Optional<?>[] current = {Optional.empty()};
        @SuppressWarnings("unchecked")
        SimpleEconomyCoinGateway gateway = new SimpleEconomyCoinGateway(
                () -> (Optional<SimpleEconomyAPI>) current[0]);
        assertEquals(CoinResult.UNAVAILABLE, gateway.deposit(P, 5, "r", "k").join());
        current[0] = Optional.of(api);
        assertEquals(CoinResult.SUCCESS, gateway.deposit(P, 5, "r", "k").join());
    }

    @Test
    void exceptionalCompletionAndThrowingApiAreFailed() {
        FakeApi api = new FakeApi();
        api.next = CompletableFuture.failedFuture(new IllegalStateException("boom"));
        SimpleEconomyCoinGateway gateway = new SimpleEconomyCoinGateway(() -> Optional.of(api));
        assertEquals(CoinResult.FAILED, gateway.withdraw(P, 5, "r", "k").join());
        api.throwing = true;
        assertEquals(CoinResult.FAILED, gateway.deposit(P, 5, "r", "k").join());
    }

    @Test
    void statusMapping() {
        assertEquals(CoinResult.SUCCESS, SimpleEconomyCoinGateway.map(TransactionResult.Status.SUCCESS));
        assertEquals(CoinResult.INSUFFICIENT_FUNDS,
                SimpleEconomyCoinGateway.map(TransactionResult.Status.INSUFFICIENT_FUNDS));
        assertEquals(CoinResult.INSUFFICIENT_FUNDS,
                SimpleEconomyCoinGateway.map(TransactionResult.Status.ACCOUNT_NOT_FOUND));
        for (TransactionResult.Status s : List.of(TransactionResult.Status.INVALID_AMOUNT,
                TransactionResult.Status.INVALID_REQUEST, TransactionResult.Status.LIMIT_EXCEEDED,
                TransactionResult.Status.IDEMPOTENCY_CONFLICT)) {
            assertEquals(CoinResult.REJECTED, SimpleEconomyCoinGateway.map(s));
        }
        assertEquals(CoinResult.BUSY, SimpleEconomyCoinGateway.map(TransactionResult.Status.BUSY));
        assertEquals(CoinResult.UNAVAILABLE, SimpleEconomyCoinGateway.map(TransactionResult.Status.UNAVAILABLE));
        assertEquals(CoinResult.FAILED, SimpleEconomyCoinGateway.map(TransactionResult.Status.FAILED));
    }
}
