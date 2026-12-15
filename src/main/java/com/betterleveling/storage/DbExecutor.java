package com.betterleveling.storage;

import com.betterleveling.core.storage.StorageException;
import com.betterleveling.core.storage.StorageState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** The single bounded database thread and its lifecycle; CONTRACTS.md 5.1. */
final class DbExecutor {

    static final String THREAD_NAME = "BetterLeveling-DB";

    private static final Logger LOG = LoggerFactory.getLogger(DbExecutor.class);
    private static final Task<Void> SHUTDOWN = new Task<>("shutdown", () -> null);

    private final ArrayBlockingQueue<Task<?>> queue;
    private final long slowOperationWarnNanos;
    private final Runnable closer;
    private final Thread thread;
    private final CountDownLatch terminated = new CountDownLatch(1);
    private final Object lock = new Object();
    private StorageState state = StorageState.OPEN;
    private boolean failed;

    DbExecutor(int queueCapacity, long slowOperationWarnMillis, Runnable closer) {
        this.queue = new ArrayBlockingQueue<>(queueCapacity);
        this.slowOperationWarnNanos = TimeUnit.MILLISECONDS.toNanos(slowOperationWarnMillis);
        this.closer = Objects.requireNonNull(closer, "closer");
        this.thread = new Thread(this::loop, THREAD_NAME);
        this.thread.setDaemon(true);
    }

    void start() {
        thread.start();
    }

    boolean isDbThread() {
        return Thread.currentThread() == thread;
    }

    StorageState state() {
        synchronized (lock) {
            return state;
        }
    }

    boolean failed() {
        synchronized (lock) {
            return failed;
        }
    }

    /** Every later job fails UNAVAILABLE; the connection is still closed by shutdown. */
    void markFailed() {
        synchronized (lock) {
            failed = true;
            if (state == StorageState.OPEN) {
                state = StorageState.FAILED;
            }
        }
    }

    /** The returned future completes on the DB thread, or on the shutdown caller when abandoned. */
    <T> CompletableFuture<T> submit(String operation, Supplier<T> job) {
        Task<T> task = new Task<>(operation, job);
        synchronized (lock) {
            if (state != StorageState.OPEN) {
                throw new StorageException(StorageException.Kind.UNAVAILABLE,
                        "storage is " + state + ": " + operation);
            }
            if (!queue.offer(task)) {
                throw new StorageException(StorageException.Kind.BUSY, "storage queue full: " + operation);
            }
        }
        return task.future;
    }

    boolean shutdown(Duration timeout) {
        if (isDbThread()) {
            throw new IllegalStateException("shutdown called on the database thread");
        }
        long deadline = System.nanoTime() + Math.max(0, timeout.toNanos());
        boolean placeSentinel;
        synchronized (lock) {
            if (state == StorageState.CLOSED) {
                return true;
            }
            placeSentinel = state != StorageState.CLOSING;
            state = StorageState.CLOSING;
        }
        try {
            if (placeSentinel && !queue.offer(SHUTDOWN, remaining(deadline), TimeUnit.NANOSECONDS)) {
                abandonQueued();
                if (!queue.offer(SHUTDOWN)) {
                    throw new IllegalStateException("queue still full after draining");
                }
            }
            if (terminated.await(remaining(deadline), TimeUnit.NANOSECONDS)) {
                return true;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        abandonQueued();
        LOG.warn("Database shutdown did not finish within {} ms", timeout.toMillis());
        return false;
    }

    private static long remaining(long deadline) {
        return Math.max(0, deadline - System.nanoTime());
    }

    private void abandonQueued() {
        List<Task<?>> drained = new ArrayList<>();
        queue.drainTo(drained);
        boolean sentinel = false;
        for (Task<?> task : drained) {
            if (task == SHUTDOWN) {
                sentinel = true;
            } else {
                task.future.completeExceptionally(new StorageException(StorageException.Kind.UNAVAILABLE,
                        "abandoned at shutdown: " + task.operation));
            }
        }
        if (sentinel && !queue.offer(SHUTDOWN)) {
            throw new IllegalStateException("could not requeue shutdown marker");
        }
    }

    private void loop() {
        while (true) {
            Task<?> task;
            try {
                task = queue.take();
            } catch (InterruptedException e) {
                continue;
            }
            if (task == SHUTDOWN) {
                break;
            }
            run(task);
        }
        try {
            closer.run();
        } catch (RuntimeException e) {
            LOG.error("Closing the database failed", e);
        }
        synchronized (lock) {
            state = StorageState.CLOSED;
        }
        terminated.countDown();
    }

    private <T> void run(Task<T> task) {
        boolean skip;
        synchronized (lock) {
            skip = failed;
        }
        try {
            if (skip) {
                task.future.completeExceptionally(new StorageException(StorageException.Kind.UNAVAILABLE,
                        "storage failed: " + task.operation));
            } else {
                task.future.complete(task.job.get());
            }
        } catch (Throwable t) {
            task.future.completeExceptionally(t);
        }
        long elapsed = System.nanoTime() - task.enqueuedAt;
        if (elapsed > slowOperationWarnNanos) {
            LOG.warn("Slow database operation {}: {} ms", task.operation, TimeUnit.NANOSECONDS.toMillis(elapsed));
        }
    }

    private static final class Task<T> {
        final String operation;
        final Supplier<T> job;
        final long enqueuedAt = System.nanoTime();
        final CompletableFuture<T> future = new CompletableFuture<>();

        Task(String operation, Supplier<T> job) {
            this.operation = operation;
            this.job = job;
        }
    }
}
