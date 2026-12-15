package com.betterleveling.storage;

import com.betterleveling.core.config.StorageSettings;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.PerkGrantRecord;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.progression.ProgressionRecord;
import com.betterleveling.core.progression.SourceTotal;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.storage.StorageException;
import com.betterleveling.core.storage.StorageState;
import com.betterleveling.core.testkit.TestClocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteStorageTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final StorageSettings SMALL_QUEUE = new StorageSettings(16, 5_000, 10_000, 60_000, 30);

    @TempDir
    Path dir;

    private final List<SqliteStorage> opened = new ArrayList<>();
    private final List<CountDownLatch> latches = new ArrayList<>();

    @AfterEach
    void cleanup() {
        latches.forEach(CountDownLatch::countDown);
        opened.forEach(SqliteStorage::close);
    }

    private Path file() {
        return dir.resolve("world/data/betterleveling/leveling.sqlite");
    }

    private SqliteStorage open(Clock clock, List<Migrations.Migration> migrations) {
        return open(clock, migrations, StorageSettings.defaults());
    }

    private SqliteStorage open(Clock clock, List<Migrations.Migration> migrations, StorageSettings settings) {
        SqliteStorage storage = SqliteStorage.open(file(), settings, Runnable::run, clock, migrations);
        opened.add(storage);
        return storage;
    }

    private SqliteStorage open() {
        return open(TestClocks.fixed(), Migrations.ALL);
    }

    private static void createAlice(SqliteStorage storage) {
        storage.transactionBlocking("create", tx -> {
            tx.progression().upsert(ProgressionRecord.newPlayer(ALICE, "Alice", tx.now()));
            return null;
        });
    }

    private CountDownLatch blockDbThread(SqliteStorage storage) throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch entered = new CountDownLatch(1);
        latches.add(release);
        storage.transaction("blocker", tx -> {
            entered.countDown();
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        });
        assertTrue(entered.await(10, TimeUnit.SECONDS));
        return release;
    }

    private List<Long> appliedAt() throws SQLException {
        List<Long> out = new ArrayList<>();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file());
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT applied_at FROM schema_migrations ORDER BY version")) {
            while (rs.next()) {
                out.add(rs.getLong(1));
            }
        }
        return out;
    }

    @Test
    void createsParentDirectoriesAndSetsPragmas() {
        SqliteStorage storage = open();
        assertTrue(Files.isRegularFile(file()));
        assertEquals("wal", storage.pragma("journal_mode"));
        assertEquals("2", storage.pragma("synchronous"));
        assertEquals("1", storage.pragma("foreign_keys"));
        assertEquals("5000", storage.pragma("busy_timeout"));
    }

    @Test
    void reopenPersistsDataAndDoesNotRerunMigrations() throws Exception {
        SqliteStorage first = open();
        createAlice(first);
        first.transactionBlocking("write", tx -> {
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.QUEST, 25, 1);
            return tx.questPayouts().insertIfAbsent(ALICE, "0A1B", 1, 25, TestClocks.TODAY, tx.now());
        });
        assertTrue(first.shutdown(Duration.ofSeconds(5)));
        assertEquals(StorageState.CLOSED, first.state());
        assertFalse(Files.exists(Path.of(file() + "-wal")) && Files.size(Path.of(file() + "-wal")) > 0);
        List<Long> before = appliedAt();

        SqliteStorage second = open(TestClocks.fixed(Instant.parse("2027-01-01T00:00:00Z")), Migrations.ALL);
        assertEquals(before, appliedAt());
        assertEquals(List.of(TestClocks.NOW.toEpochMilli()), before);
        assertEquals("Alice", second.transactionBlocking("read",
                tx -> tx.progression().find(ALICE)).orElseThrow().lastKnownName());
        assertEquals(new SourceTotal(25, 1), second.transactionBlocking("read",
                tx -> tx.xpLedger().totals(ALICE, TestClocks.TODAY)).get(XpSource.QUEST));
        boolean paidAgain = second.transactionBlocking("read",
                tx -> tx.questPayouts().insertIfAbsent(ALICE, "0A1B", 2, 50, TestClocks.TODAY, tx.now()));
        assertFalse(paidAgain);
        try (Stream<Path> files = Files.list(file().getParent())) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().endsWith(".bak")));
        }
    }

    @Test
    void upgradeBacksUpFirstAndKeepsThreeNewestBackups() throws Exception {
        SqliteStorage v1 = open();
        createAlice(v1);
        assertTrue(v1.shutdown(Duration.ofSeconds(5)));
        Path parent = file().getParent();
        for (String stamp : List.of("20240101000000", "20250101000000", "20260101000000")) {
            Files.writeString(parent.resolve("leveling.sqlite.v1-" + stamp + ".bak"), "old");
        }
        Files.writeString(parent.resolve("unrelated.v1-20200101000000.bak"), "keep");
        List<Migrations.Migration> v2 = List.of(Migrations.V1_INITIAL,
                new Migrations.Migration(2, "fake_v2", List.of("CREATE TABLE fake_v2 (x INTEGER NOT NULL)")));

        SqliteStorage upgraded = open(TestClocks.fixed(), v2);
        Path backup = Migrations.backupPath(file(), 1, TestClocks.fixed());
        assertEquals("leveling.sqlite.v1-20261215120000.bak", backup.getFileName().toString());
        assertTrue(Files.isRegularFile(backup));
        assertFalse(Files.exists(parent.resolve("leveling.sqlite.v1-20240101000000.bak")));
        assertTrue(Files.exists(parent.resolve("leveling.sqlite.v1-20250101000000.bak")));
        assertTrue(Files.exists(parent.resolve("leveling.sqlite.v1-20260101000000.bak")));
        assertTrue(Files.exists(parent.resolve("unrelated.v1-20200101000000.bak")));
        assertEquals(2, appliedAt().size());
        assertEquals(Optional.of("Alice"), upgraded.transactionBlocking("read",
                tx -> tx.progression().find(ALICE).map(ProgressionRecord::lastKnownName)));
        assertTrue(upgraded.shutdown(Duration.ofSeconds(5)));

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + backup);
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT max(version), count(*) FROM schema_migrations "
                     + "JOIN player_progression")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
            assertEquals(1, rs.getInt(2));
        }

        StorageException newer = assertThrows(StorageException.class, () -> open());
        assertEquals(StorageException.Kind.FAILED, newer.kind());
        assertTrue(newer.getMessage().contains("newer"), newer.getMessage());
    }

    @Test
    void failedMigrationRollsBackAndFailsOpen() throws Exception {
        assertTrue(open().shutdown(Duration.ofSeconds(5)));
        List<Migrations.Migration> broken = List.of(Migrations.V1_INITIAL, new Migrations.Migration(2, "broken",
                List.of("CREATE TABLE half_done (x INTEGER)", "THIS IS NOT SQL")));
        StorageException e = assertThrows(StorageException.class, () -> open(TestClocks.fixed(), broken));
        assertEquals(StorageException.Kind.FAILED, e.kind());
        assertEquals(1, appliedAt().size());
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file());
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT count(*) FROM sqlite_master WHERE name = 'half_done'")) {
            assertTrue(rs.next());
            assertEquals(0, rs.getInt(1));
        }
    }

    @Test
    void notADatabaseFailsOpen() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "this is definitely not an sqlite database file, padded to be long enough....");
        StorageException e = assertThrows(StorageException.class, this::open);
        assertEquals(StorageException.Kind.FAILED, e.kind());
    }

    @Test
    void queueFullIsBusyWithoutRunning() throws Exception {
        SqliteStorage storage = open(TestClocks.fixed(), Migrations.ALL, SMALL_QUEUE);
        createAlice(storage);
        CountDownLatch release = blockDbThread(storage);
        List<CompletableFuture<Object>> queued = new ArrayList<>();
        for (int i = 0; i < SMALL_QUEUE.queueCapacity(); i++) {
            queued.add(storage.transaction("fill", tx -> {
                tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.LOGIN, 1, 1);
                return null;
            }));
        }
        CompletableFuture<Object> rejected = storage.transaction("overflow", tx -> {
            tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.ADMIN, 1000, 1);
            return null;
        });
        ExecutionException e = assertThrows(ExecutionException.class, () -> rejected.get(5, TimeUnit.SECONDS));
        assertEquals(StorageException.Kind.BUSY, assertInstanceOf(StorageException.class, e.getCause()).kind());
        StorageException blocking = assertThrows(StorageException.class,
                () -> storage.transactionBlocking("overflow", tx -> null));
        assertEquals(StorageException.Kind.BUSY, blocking.kind());
        release.countDown();
        CompletableFuture.allOf(queued.toArray(CompletableFuture[]::new)).get(10, TimeUnit.SECONDS);
        var totals = storage.transactionBlocking("read", tx -> tx.xpLedger().totals(ALICE, TestClocks.TODAY));
        assertEquals(new SourceTotal(16, 16), totals.get(XpSource.LOGIN));
        assertEquals(SourceTotal.ZERO, totals.get(XpSource.ADMIN));
    }

    @Test
    void shutdownBarrierDrainsQueuedWork() throws Exception {
        SqliteStorage storage = open();
        createAlice(storage);
        CountDownLatch release = blockDbThread(storage);
        List<CompletableFuture<Object>> queued = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            queued.add(storage.transaction("queued", tx -> {
                tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.MINING, 2, 1);
                return null;
            }));
        }
        AtomicReference<Boolean> result = new AtomicReference<>();
        Thread stopper = new Thread(() -> result.set(storage.shutdown(Duration.ofSeconds(20))));
        stopper.start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (storage.state() != StorageState.CLOSING && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        assertEquals(StorageState.CLOSING, storage.state());
        ExecutionException late = assertThrows(ExecutionException.class,
                () -> storage.transaction("late", tx -> null).get(5, TimeUnit.SECONDS));
        assertEquals(StorageException.Kind.UNAVAILABLE,
                assertInstanceOf(StorageException.class, late.getCause()).kind());
        release.countDown();
        stopper.join(TimeUnit.SECONDS.toMillis(20));
        assertEquals(Boolean.TRUE, result.get());
        assertEquals(StorageState.CLOSED, storage.state());
        for (CompletableFuture<Object> f : queued) {
            assertTrue(f.isDone() && !f.isCompletedExceptionally());
        }
        assertTrue(storage.shutdown(Duration.ofSeconds(1)));

        SqliteStorage reopened = open();
        assertEquals(new SourceTotal(20, 10), reopened.transactionBlocking("read",
                tx -> tx.xpLedger().totals(ALICE, TestClocks.TODAY)).get(XpSource.MINING));
    }

    @Test
    void shutdownTimeoutAbandonsQueuedWork() throws Exception {
        SqliteStorage storage = open();
        CountDownLatch release = blockDbThread(storage);
        CompletableFuture<Object> queued = storage.transaction("queued", tx -> null);
        assertFalse(storage.shutdown(Duration.ofMillis(50)));
        assertEquals(StorageState.CLOSING, storage.state());
        ExecutionException e = assertThrows(ExecutionException.class, () -> queued.get(5, TimeUnit.SECONDS));
        assertEquals(StorageException.Kind.UNAVAILABLE,
                assertInstanceOf(StorageException.class, e.getCause()).kind());
        release.countDown();
        assertTrue(storage.shutdown(Duration.ofSeconds(10)));
        assertEquals(StorageState.CLOSED, storage.state());
    }

    @Test
    void runtimeExceptionRollsBackWholeTransactionAndKeepsStorageOpen() {
        SqliteStorage storage = open();
        IllegalArgumentException boom = new IllegalArgumentException("boom");
        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> storage.transactionBlocking("fail", tx -> {
                    tx.progression().upsert(ProgressionRecord.newPlayer(ALICE, "Alice", tx.now()));
                    tx.xpLedger().add(ALICE, TestClocks.TODAY, XpSource.LOGIN, 5, 1);
                    throw boom;
                }));
        assertEquals(boom, thrown);
        assertEquals(StorageState.OPEN, storage.state());
        assertEquals(Optional.empty(), storage.transactionBlocking("read", tx -> tx.progression().find(ALICE)));
    }

    @Test
    void constraintViolationRollsBackEarlierWritesAndKeepsStorageOpen() {
        SqliteStorage storage = open();
        StorageException e = assertThrows(StorageException.class, () -> storage.transactionBlocking("fail", tx -> {
            tx.progression().upsert(ProgressionRecord.newPlayer(ALICE, "Alice", tx.now()));
            tx.cosmetics().grant(UUID.randomUUID(), new OwnedCosmetic("x", CosmeticSource.ADMIN, 1));
            return null;
        }));
        assertEquals(StorageException.Kind.CONSTRAINT, e.kind());
        assertEquals(StorageState.OPEN, storage.state());
        assertEquals(Optional.empty(), storage.transactionBlocking("read", tx -> tx.progression().find(ALICE)));
    }

    @Test
    void failingHookMarksFailedButDeliversCommittedValue() throws Exception {
        SqliteStorage storage = open();
        CompletableFuture<String> future = storage.transaction("hook", tx -> {
            tx.progression().upsert(ProgressionRecord.newPlayer(ALICE, "Alice", tx.now()));
            tx.afterCommit(() -> {
                throw new IllegalStateException("hook");
            });
            return "committed";
        });
        assertEquals("committed", future.get(5, TimeUnit.SECONDS));
        assertEquals(StorageState.FAILED, storage.state());
        StorageException later = assertThrows(StorageException.class,
                () -> storage.transactionBlocking("later", tx -> null));
        assertEquals(StorageException.Kind.UNAVAILABLE, later.kind());
        assertTrue(storage.shutdown(Duration.ofSeconds(5)));
        assertEquals(StorageState.CLOSED, storage.state());
        assertEquals(Optional.of("Alice"), open().transactionBlocking("read",
                tx -> tx.progression().find(ALICE).map(ProgressionRecord::lastKnownName)));
    }

    @Test
    void blockingOnTheDbThreadIsRejected() {
        SqliteStorage storage = open();
        assertThrows(IllegalStateException.class, () -> storage.transactionBlocking("outer",
                tx -> storage.transactionBlocking("inner", inner -> null)));
        assertEquals(StorageState.OPEN, storage.state());
    }

    @Test
    void txCannotBeUsedAfterItsWorkReturns() {
        SqliteStorage storage = open();
        var leaked = storage.transactionBlocking("leak", tx -> tx);
        assertThrows(IllegalStateException.class, () -> leaked.progression().all());
        assertThrows(IllegalStateException.class, () -> leaked.afterCommit(() -> { }));
    }

    @Test
    void futuresCompleteOnTheCallbackExecutorAndRunOnTheDbThread() throws Exception {
        List<Runnable> callbacks = new ArrayList<>();
        Executor recording = r -> {
            synchronized (callbacks) {
                callbacks.add(r);
            }
        };
        SqliteStorage storage = SqliteStorage.open(file(), StorageSettings.defaults(), recording, TestClocks.fixed());
        opened.add(storage);
        CompletableFuture<String> future = storage.transaction("thread", tx -> Thread.currentThread().getName());
        assertEquals("BetterLeveling-DB", storage.transactionBlocking("thread", tx -> Thread.currentThread().getName()));
        assertFalse(future.isDone());
        synchronized (callbacks) {
            assertEquals(1, callbacks.size());
            callbacks.get(0).run();
        }
        assertEquals(DbExecutor.THREAD_NAME, future.get(1, TimeUnit.SECONDS));
    }

    @Test
    void dailyDayStoresRerollsAndSeveralBonusChoices() {
        SqliteStorage storage = open();
        createAlice(storage);
        DailyDay day = new DailyDay(ALICE, TestClocks.TODAY, 2, true, List.of(
                regular(0, 256, true), regular(1, 3, false), regular(2, 0, false),
                quest(3, "0A1B2C3D", 1, false), quest(4, "0A1B2C3E", 0, false), quest(5, "0A1B2C3F", 0, false)));
        storage.transactionBlocking("save", tx -> {
            tx.dailies().save(day);
            return null;
        });
        DailyDay rerolled = day.withRerollsUsed(3).with(quest(4, "0A1B2C40", 0, false));
        storage.transactionBlocking("reroll", tx -> {
            tx.dailies().save(rerolled);
            return null;
        });
        assertTrue(storage.shutdown(Duration.ofSeconds(5)));
        DailyDay read = open().transactionBlocking("read", tx -> tx.dailies().find(ALICE, TestClocks.TODAY))
                .orElseThrow();
        assertEquals(rerolled, read);
        assertEquals(3, read.assignments().stream().filter(DailyAssignment::bonus).count());
        assertEquals("0A1B2C40", read.slot(4).orElseThrow().target());
        assertNotEquals(day, read);
    }

    @Test
    void perkGrantPreWriteRoundTripsAndClears() {
        SqliteStorage storage = open();
        createAlice(storage);
        PerkGrantRecord pending = new PerkGrantRecord(ALICE, new ChunkExtras(10, 1), new PerkTargets(2, 0, 1),
                new ChunkExtras(12, 1), Optional.of(new ChunkExtras(10, 1)), 5);
        storage.transactionBlocking("pending", tx -> {
            tx.perkGrants().upsert(pending);
            return null;
        });
        assertTrue(storage.shutdown(Duration.ofSeconds(5)));
        SqliteStorage reopened = open();
        assertEquals(Optional.of(pending), reopened.transactionBlocking("read", tx -> tx.perkGrants().find(ALICE)));
        PerkGrantRecord confirmed = pending.withWritten(new ChunkExtras(12, 1), 6);
        reopened.transactionBlocking("confirm", tx -> {
            tx.perkGrants().upsert(confirmed);
            return null;
        });
        assertEquals(Optional.of(confirmed), reopened.transactionBlocking("read", tx -> tx.perkGrants().find(ALICE)));
        assertEquals(Optional.empty(), confirmed.preWrite());
    }

    private static DailyAssignment regular(int slot, int progress, boolean paid) {
        return new DailyAssignment(slot, "mine_any", ChallengeType.MINE_BLOCK, "*", "Mine 256 blocks", 256,
                progress, false, 35, 10, paid);
    }

    private static DailyAssignment quest(int slot, String questId, int progress, boolean paid) {
        return new DailyAssignment(slot, DailyAssignment.QUEST_TEMPLATE_ID, ChallengeType.COMPLETE_QUEST, questId,
                "Complete quest " + questId, 1, progress, true, 120, 50, paid);
    }
}
