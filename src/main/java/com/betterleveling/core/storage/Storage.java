package com.betterleveling.core.storage;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Single bounded DB thread. Implemented by storage.SqliteStorage; CONTRACTS.md section 5. */
public interface Storage extends AutoCloseable {

    /** COMMIT, then afterCommit hooks, then completion on the callback executor. Fails with StorageException. */
    <T> CompletableFuture<T> transaction(String operation, TxWork<T> work);

    /** Startup, shutdown and tests only: waits on the calling thread and returns without the callback executor. */
    <T> T transactionBlocking(String operation, TxWork<T> work);

    StorageState state();

    /** Barrier: stops accepting work, drains the queue, checkpoints and closes; false on timeout. */
    boolean shutdown(Duration timeout);

    @Override
    void close();
}
