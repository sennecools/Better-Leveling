package com.betterleveling.core.testkit;

import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.economy.CoinKeys;
import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.economy.CoinTxStatus;
import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.PerkGrantRecord;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.progression.ProgressionRecord;
import com.betterleveling.core.progression.SourceTotal;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.storage.Storage;
import com.betterleveling.core.storage.StorageException;
import com.betterleveling.core.storage.StorageState;
import com.betterleveling.core.storage.TxWork;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Shared Storage semantics; storage.SqliteStorageContractTest and InMemoryStorageTest both extend it. */
public abstract class StorageContractTest {

    protected static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    protected static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    protected Storage storage;

    /** A fresh, empty, OPEN storage whose callbacks run inline and whose clock is clock. */
    protected abstract Storage open(Clock clock) throws Exception;

    @BeforeEach
    void openStorage() throws Exception {
        storage = open(TestClocks.fixed());
    }

    @AfterEach
    void closeStorage() {
        storage.close();
    }

    protected void createPlayer(UUID player, String name) {
        storage.transactionBlocking("test.create", tx -> {
            tx.progression().upsert(ProgressionRecord.newPlayer(player, name, tx.now()));
            return null;
        });
    }

    @Test
    void progressionRoundTripsAndListsOrderedByUuid() {
        createPlayer(BOB, "Bob");
        createPlayer(ALICE, "Alice");
        ProgressionRecord updated = new ProgressionRecord(ALICE, "Alice2", 7, 42, 900, 1, 2);
        storage.transactionBlocking("test", tx -> {
            tx.progression().upsert(updated);
            return null;
        });
        List<ProgressionRecord> all = storage.transactionBlocking("test", tx -> tx.progression().all());
        assertEquals(List.of(ALICE, BOB), all.stream().map(ProgressionRecord::player).toList());
        assertEquals(updated, all.get(0));
        assertEquals(Optional.empty(), storage.transactionBlocking("test",
                tx -> tx.progression().find(UUID.randomUUID())));
    }

    @Test
    void nowIsTheClockAtBegin() {
        long now = storage.transactionBlocking("test", tx -> tx.now());
        assertEquals(TestClocks.NOW.toEpochMilli(), now);
    }

    @Test
    void ledgerAccumulatesPerSourceAndPrunes() {
        createPlayer(ALICE, "Alice");
        storage.transactionBlocking("test", tx -> {
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.QUEST, 10, 1);
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.QUEST, 0, 1);
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.ADMIN, 500, 1);
            tx.xpLedger().add(ALICE, TestClocks.TODAY.minusDays(3), XpSource.LOGIN, 20, 1);
            return null;
        });
        var totals = storage.transactionBlocking("test", tx -> tx.xpLedger().totals(ALICE, TestClocks.TODAY));
        assertEquals(new SourceTotal(10, 2), totals.get(XpSource.QUEST));
        assertEquals(10, totals.cappedTotal());
        assertEquals(1, (int) storage.transactionBlocking("test",
                tx -> tx.xpLedger().deleteBefore(TestClocks.TODAY.minusDays(1))));
        assertEquals(SourceTotal.ZERO, storage.transactionBlocking("test",
                tx -> tx.xpLedger().totals(ALICE, TestClocks.TODAY.minusDays(3))).get(XpSource.LOGIN));
    }

    @Test
    void loginStreakCountsConsecutiveLoginDays() {
        createPlayer(ALICE, "Alice");
        storage.transactionBlocking("test", tx -> {
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.LOGIN, 20, 1);
            tx.xpLedger().add(ALICE, TestClocks.TODAY.minusDays(1), XpSource.LOGIN, 20, 1);
            tx.xpLedger().add(ALICE, TestClocks.TODAY.minusDays(2), XpSource.LOGIN, 20, 1);
            tx.xpLedger().add(ALICE, TestClocks.TODAY.minusDays(4), XpSource.LOGIN, 20, 1);
            tx.xpLedger().add(ALICE, TestClocks.TODAY.minusDays(3), XpSource.QUEST, 10, 1);
            return null;
        });
        assertEquals(3, (int) storage.transactionBlocking("test",
                tx -> tx.xpLedger().loginStreak(ALICE, TestClocks.TODAY)));
        assertEquals(3, (int) storage.transactionBlocking("test",
                tx -> tx.xpLedger().loginStreak(ALICE, TestClocks.TODAY.plusDays(1))));
        assertEquals(0, (int) storage.transactionBlocking("test",
                tx -> tx.xpLedger().loginStreak(ALICE, TestClocks.TODAY.plusDays(2))));
    }

    @Test
    void questPayoutIsUniquePerPlayerAndQuest() {
        createPlayer(ALICE, "Alice");
        createPlayer(BOB, "Bob");
        assertTrue(bool(tx -> tx.questPayouts().insertIfAbsent(ALICE, "0123ABCD", 2, 5, TestClocks.TODAY, tx.now())));
        assertFalse(bool(tx -> tx.questPayouts().insertIfAbsent(ALICE, "0123ABCD", 3, 9, TestClocks.TODAY, tx.now())));
        assertTrue(bool(tx -> tx.questPayouts().insertIfAbsent(BOB, "0123ABCD", 2, 5, TestClocks.TODAY, tx.now())));
        assertTrue(bool(tx -> tx.questPayouts().exists(ALICE, "0123ABCD")));
    }

    @Test
    void dailyDayIsReplacedAsAWhole() {
        createPlayer(ALICE, "Alice");
        DailyDay first = new DailyDay(ALICE, TestClocks.TODAY, 0, false, List.of(
                assignment(0, 0, false), assignment(1, 0, false), assignment(2, 0, false)));
        DailyDay second = new DailyDay(ALICE, TestClocks.TODAY, 1, true, List.of(
                assignment(0, 5, false), assignment(1, 0, false), assignment(3, 0, true)));
        storage.transactionBlocking("test", tx -> {
            tx.dailies().save(first);
            tx.dailies().save(second);
            tx.dailies().save(new DailyDay(ALICE, TestClocks.TODAY.minusDays(10), 0, false, List.of()));
            return null;
        });
        assertEquals(Optional.of(second), storage.transactionBlocking("test",
                tx -> tx.dailies().find(ALICE, TestClocks.TODAY)));
        assertEquals(1, (int) storage.transactionBlocking("test",
                tx -> tx.dailies().deleteBefore(TestClocks.TODAY.minusDays(7))));
        assertTrue(bool(tx -> tx.dailies().delete(ALICE, TestClocks.TODAY)));
        assertEquals(Optional.empty(), storage.transactionBlocking("test",
                tx -> tx.dailies().find(ALICE, TestClocks.TODAY)));
    }

    @Test
    void cosmeticsGrantRevokeAndLoadout() {
        createPlayer(ALICE, "Alice");
        OwnedCosmetic a = new OwnedCosmetic("title_novice", CosmeticSource.MILESTONE, 5);
        OwnedCosmetic b = new OwnedCosmetic("badge_heart", CosmeticSource.PURCHASE, 3);
        Loadout loadout = Loadout.EMPTY.withEquipped(CosmeticCategory.TITLE, Optional.of("title_novice"))
                .withToggle(CosmeticToggle.SEE_OTHER_TRAILS, false);
        storage.transactionBlocking("test", tx -> {
            assertTrue(tx.cosmetics().grant(ALICE, a));
            assertTrue(tx.cosmetics().grant(ALICE, b));
            assertFalse(tx.cosmetics().grant(ALICE, new OwnedCosmetic("title_novice", CosmeticSource.ADMIN, 9)));
            tx.cosmetics().saveLoadout(ALICE, loadout);
            return null;
        });
        assertEquals(List.of(b, a), storage.transactionBlocking("test", tx -> tx.cosmetics().owned(ALICE)));
        assertEquals(Map.of(ALICE, List.of(b, a)), storage.transactionBlocking("test",
                tx -> tx.cosmetics().allOwned()));
        assertEquals(loadout, storage.transactionBlocking("test", tx -> tx.cosmetics().loadout(ALICE)));
        assertEquals(Map.of(ALICE, loadout), storage.transactionBlocking("test", tx -> tx.cosmetics().allLoadouts()));
        assertEquals(Loadout.EMPTY, storage.transactionBlocking("test", tx -> tx.cosmetics().loadout(BOB)));
        assertTrue(bool(tx -> tx.cosmetics().revoke(ALICE, "badge_heart")));
        assertFalse(bool(tx -> tx.cosmetics().revoke(ALICE, "badge_heart")));
        storage.transactionBlocking("test", tx -> {
            tx.cosmetics().saveLoadout(ALICE, Loadout.EMPTY);
            return null;
        });
        assertEquals(Map.of(), storage.transactionBlocking("test", tx -> tx.cosmetics().allLoadouts()));
    }

    @Test
    void perkGrantsUpsert() {
        createPlayer(ALICE, "Alice");
        PerkGrantRecord first = new PerkGrantRecord(ALICE, new ChunkExtras(3, 1), new PerkTargets(2, 0, 1),
                new ChunkExtras(5, 1), 10);
        PerkGrantRecord second = first.withWritten(new ChunkExtras(7, 2), 20);
        storage.transactionBlocking("test", tx -> {
            tx.perkGrants().upsert(first);
            tx.perkGrants().upsert(second);
            return null;
        });
        assertEquals(Optional.of(second), storage.transactionBlocking("test", tx -> tx.perkGrants().find(ALICE)));
    }

    @Test
    void coinTransactionsJournal() {
        createPlayer(ALICE, "Alice");
        String k1 = CoinKeys.milestone(ALICE, 10);
        String k2 = CoinKeys.purchase(UUID.fromString("11111111-1111-1111-1111-111111111111"));
        CoinTransaction t1 = CoinTransaction.pending(k1, ALICE, CoinPurpose.MILESTONE_REWARD, "10", 1000, 1);
        CoinTransaction t2 = CoinTransaction.pending(k2, ALICE, CoinPurpose.COSMETIC_PURCHASE, "badge_heart", 500, 2);
        storage.transactionBlocking("test", tx -> {
            assertTrue(tx.coinTransactions().insertIfAbsent(t1));
            assertTrue(tx.coinTransactions().insertIfAbsent(t2));
            assertFalse(tx.coinTransactions().insertIfAbsent(t1));
            tx.coinTransactions().update(t1.withAttempt(5).withStatus(CoinTxStatus.COMPLETED, 6));
            return null;
        });
        assertEquals(List.of(t2), storage.transactionBlocking("test", tx -> tx.coinTransactions().pending()));
        CoinTransaction done = storage.transactionBlocking("test", tx -> tx.coinTransactions().find(k1)).orElseThrow();
        assertEquals(CoinTxStatus.COMPLETED, done.status());
        assertEquals(1, done.attempts());
        assertEquals(1, done.createdAt());
        assertEquals(6, done.updatedAt());
        assertEquals(List.of(t2), storage.transactionBlocking("test",
                tx -> tx.coinTransactions().byPlayer(ALICE, CoinPurpose.COSMETIC_PURCHASE)));
        StorageException missing = assertThrows(StorageException.class, () -> storage.transactionBlocking("test", tx -> {
            tx.coinTransactions().update(CoinTransaction.pending(CoinKeys.milestone(ALICE, 99), ALICE,
                    CoinPurpose.MILESTONE_REWARD, "99", 1, 1));
            return null;
        }));
        assertEquals(StorageException.Kind.CONSTRAINT, missing.kind());
    }

    @Test
    void childRowsRequireProgressionRow() {
        StorageException e = assertThrows(StorageException.class, () -> storage.transactionBlocking("test", tx -> {
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.LOGIN, 20, 1);
            return null;
        }));
        assertEquals(StorageException.Kind.CONSTRAINT, e.kind());
    }

    @Test
    void exceptionRollsBackAndSkipsHooks() {
        createPlayer(ALICE, "Alice");
        List<String> hooks = new ArrayList<>();
        assertThrows(IllegalStateException.class, () -> storage.transactionBlocking("test", tx -> {
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.LOGIN, 20, 1);
            tx.afterCommit(() -> hooks.add("never"));
            throw new IllegalStateException("boom");
        }));
        assertEquals(List.of(), hooks);
        assertEquals(SourceTotal.ZERO, storage.transactionBlocking("test",
                tx -> tx.xpLedger().totals(ALICE, TestClocks.TODAY)).get(XpSource.LOGIN));
    }

    @Test
    void rollbackOnlyDiscardsWritesButReturnsValue() {
        createPlayer(ALICE, "Alice");
        String value = storage.transactionBlocking("test", tx -> {
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.LOGIN, 20, 1);
            tx.setRollbackOnly();
            return "kept";
        });
        assertEquals("kept", value);
        assertEquals(SourceTotal.ZERO, storage.transactionBlocking("test",
                tx -> tx.xpLedger().totals(ALICE, TestClocks.TODAY)).get(XpSource.LOGIN));
    }

    @Test
    void hooksRunInOrderBeforeFutureCompletes() throws Exception {
        createPlayer(ALICE, "Alice");
        List<String> order = new ArrayList<>();
        CompletableFuture<String> future = storage.transaction("test", tx -> {
            tx.afterCommit(() -> order.add("hook1"));
            tx.afterCommit(() -> order.add("hook2"));
            return "done";
        });
        assertEquals("done", future.thenApply(v -> {
            order.add("callback");
            return v;
        }).get(5, TimeUnit.SECONDS));
        assertEquals(List.of("hook1", "hook2", "callback"), order);
    }

    @Test
    void asyncFailureCompletesExceptionallyWithStorageException() {
        CompletableFuture<Object> future = storage.transaction("test", tx -> {
            tx.xpLedger().add(BOB, TestClocks.TODAY, XpSource.LOGIN, 20, 1);
            return null;
        });
        ExecutionException e = assertThrows(ExecutionException.class, () -> future.get(5, TimeUnit.SECONDS));
        assertInstanceOf(StorageException.class, e.getCause());
    }

    @Test
    void closedStorageRejectsWithUnavailable() throws Exception {
        assertTrue(storage.shutdown(Duration.ofSeconds(5)));
        assertEquals(StorageState.CLOSED, storage.state());
        ExecutionException e = assertThrows(ExecutionException.class,
                () -> storage.transaction("test", tx -> null).get(5, TimeUnit.SECONDS));
        StorageException cause = assertInstanceOf(StorageException.class, e.getCause());
        assertEquals(StorageException.Kind.UNAVAILABLE, cause.kind());
    }

    private boolean bool(TxWork<Boolean> work) {
        return storage.transactionBlocking("test", work);
    }

    protected static DailyAssignment assignment(int slot, int progress, boolean bonus) {
        return new DailyAssignment(slot, "mine_any", ChallengeType.MINE_BLOCK, "*", "Mine 256 blocks", 256,
                progress, bonus, bonus ? 60 : 35, 0, false);
    }
}
