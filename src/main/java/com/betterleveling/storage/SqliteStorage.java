package com.betterleveling.storage;

import com.betterleveling.core.config.StorageSettings;
import com.betterleveling.core.storage.Storage;
import com.betterleveling.core.storage.StorageException;
import com.betterleveling.core.storage.StorageState;
import com.betterleveling.core.storage.TxWork;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.SQLiteDataSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

/** SQLite (WAL) implementation of Storage with one connection on one bounded DB thread; CONTRACTS.md 5. */
public final class SqliteStorage implements Storage {

    private static final Logger LOG = LoggerFactory.getLogger(SqliteStorage.class);

    private final Sql sql;
    private final StorageSettings settings;
    private final Executor callbackExecutor;
    private final Clock clock;
    private final DbExecutor executor;

    private SqliteStorage(Sql sql, StorageSettings settings, Executor callbackExecutor, Clock clock) {
        this.sql = sql;
        this.settings = settings;
        this.callbackExecutor = callbackExecutor;
        this.clock = clock;
        this.executor = new DbExecutor(settings.queueCapacity(), settings.slowOperationWarnMillis(), this::closeConnection);
    }

    /** Throws StorageException(FAILED) on open or migration failure; creates parent directories. */
    public static SqliteStorage open(Path databaseFile, StorageSettings settings, Executor callbackExecutor,
                                     Clock clock) {
        return open(databaseFile, settings, callbackExecutor, clock, Migrations.ALL);
    }

    static SqliteStorage open(Path databaseFile, StorageSettings settings, Executor callbackExecutor, Clock clock,
                              List<Migrations.Migration> migrations) {
        Objects.requireNonNull(databaseFile, "databaseFile");
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(callbackExecutor, "callbackExecutor");
        Objects.requireNonNull(clock, "clock");
        Path file = databaseFile.toAbsolutePath();
        try {
            Files.createDirectories(file.getParent());
        } catch (IOException e) {
            throw new StorageException(StorageException.Kind.FAILED, "cannot create " + file.getParent(), e);
        }
        Sql sql = connect(file, settings);
        try {
            configure(sql, settings);
            Migrations.apply(sql, file, clock, migrations);
        } catch (RuntimeException e) {
            closeQuietly(sql, e);
            throw e instanceof StorageException s && s.kind() == StorageException.Kind.FAILED ? s
                    : new StorageException(StorageException.Kind.FAILED, "cannot open database " + file, e);
        }
        SqliteStorage storage = new SqliteStorage(sql, settings, callbackExecutor, clock);
        storage.executor.start();
        LOG.info("Opened database {}", file);
        return storage;
    }

    private static Sql connect(Path file, StorageSettings settings) {
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + file);
        try {
            Connection connection = source.getConnection();
            connection.setAutoCommit(true);
            return new Sql(connection);
        } catch (SQLException e) {
            throw new StorageException(StorageException.Kind.FAILED, "cannot open database " + file, e);
        }
    }

    private static void configure(Sql sql, StorageSettings settings) {
        int busyTimeout = (int) Math.min(Integer.MAX_VALUE, settings.busyTimeoutMillis());
        sql.execute("PRAGMA foreign_keys = ON");
        sql.execute("PRAGMA synchronous = FULL");
        sql.execute("PRAGMA busy_timeout = " + busyTimeout);
        String journal = pragma(sql, "journal_mode = WAL");
        require("journal_mode", "wal", journal.toLowerCase(Locale.ROOT));
        require("foreign_keys", "1", pragma(sql, "foreign_keys"));
        require("synchronous", "2", pragma(sql, "synchronous"));
        require("busy_timeout", Integer.toString(busyTimeout), pragma(sql, "busy_timeout"));
    }

    private static void require(String pragma, String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new StorageException(StorageException.Kind.FAILED,
                    "PRAGMA " + pragma + " is " + actual + ", expected " + expected);
        }
    }

    private static String pragma(Sql sql, String pragma) {
        return sql.one("PRAGMA " + pragma, row -> row.getString(1)).orElse("");
    }

    @Override
    public <T> CompletableFuture<T> transaction(String operation, TxWork<T> work) {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(work, "work");
        CompletableFuture<T> result = new CompletableFuture<>();
        CompletableFuture<T> raw;
        try {
            raw = executor.submit(operation, () -> runTransaction(operation, work));
        } catch (StorageException e) {
            deliver(operation, result, null, e);
            return result;
        }
        raw.whenComplete((value, error) -> deliver(operation, result, value, error));
        return result;
    }

    @Override
    public <T> T transactionBlocking(String operation, TxWork<T> work) {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(work, "work");
        if (executor.isDbThread()) {
            throw new IllegalStateException("transactionBlocking called on the database thread: " + operation);
        }
        CompletableFuture<T> raw = executor.submit(operation, () -> runTransaction(operation, work));
        try {
            return raw.join();
        } catch (CompletionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException r) {
                throw r;
            }
            if (cause instanceof Error err) {
                throw err;
            }
            throw new StorageException(StorageException.Kind.FAILED, operation + " failed", cause);
        }
    }

    /** Test support: reads one PRAGMA value on the DB thread. */
    String pragma(String name) {
        return executor.submit("pragma." + name, () -> pragma(sql, name)).join();
    }

    @Override
    public StorageState state() {
        return executor.state();
    }

    @Override
    public boolean shutdown(Duration timeout) {
        Objects.requireNonNull(timeout, "timeout");
        return executor.shutdown(timeout);
    }

    @Override
    public void close() {
        shutdown(settings.shutdownTimeout());
    }

    private <T> T runTransaction(String operation, TxWork<T> work) {
        sql.takeFatal();
        try {
            sql.execute("BEGIN IMMEDIATE");
        } catch (StorageException e) {
            if (sql.takeFatal() != null) {
                executor.markFailed();
            }
            throw e;
        }
        SqliteTx tx = new SqliteTx(sql, clock.millis());
        T value;
        try {
            value = work.run(tx);
        } catch (RuntimeException | Error e) {
            tx.finish();
            rollback(operation, e);
            throw e;
        }
        tx.finish();
        StorageException fatal = sql.takeFatal();
        if (fatal != null) {
            rollback(operation, fatal);
            executor.markFailed();
            throw fatal;
        }
        if (tx.rollbackOnly()) {
            rollback(operation, null);
            return value;
        }
        try {
            sql.execute("COMMIT");
        } catch (StorageException e) {
            rollback(operation, e);
            throw e;
        }
        for (Runnable hook : tx.hooks()) {
            try {
                hook.run();
            } catch (RuntimeException e) {
                LOG.error("afterCommit hook of {} failed; storage marked FAILED", operation, e);
                executor.markFailed();
            }
        }
        return value;
    }

    private void rollback(String operation, Throwable cause) {
        try {
            sql.execute("ROLLBACK");
        } catch (StorageException e) {
            LOG.error("ROLLBACK of {} failed; storage marked FAILED", operation, e);
            if (cause != null) {
                cause.addSuppressed(e);
            }
            executor.markFailed();
        }
        if (sql.takeFatal() != null) {
            executor.markFailed();
        }
    }

    private <T> void deliver(String operation, CompletableFuture<T> result, T value, Throwable error) {
        try {
            callbackExecutor.execute(() -> {
                if (error == null) {
                    result.complete(value);
                } else {
                    result.completeExceptionally(error);
                }
            });
        } catch (RuntimeException e) {
            LOG.error("Callback executor rejected the completion of {}", operation, e);
        }
    }

    private void closeConnection() {
        if (!executor.failed()) {
            try {
                pragma(sql, "wal_checkpoint(TRUNCATE)");
            } catch (StorageException e) {
                LOG.warn("WAL checkpoint at shutdown failed", e);
            }
        }
        try {
            sql.close();
        } catch (SQLException e) {
            LOG.error("Closing the database connection failed", e);
        }
    }

    private static void closeQuietly(Sql sql, RuntimeException cause) {
        try {
            sql.close();
        } catch (SQLException e) {
            cause.addSuppressed(e);
        }
    }
}
