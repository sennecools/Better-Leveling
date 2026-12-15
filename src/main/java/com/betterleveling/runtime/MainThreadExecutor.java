package com.betterleveling.runtime;

import java.util.Objects;
import java.util.concurrent.Executor;

/** §0 main thread: the server queue while running, inline on the caller once the server is stopping. */
final class MainThreadExecutor implements Executor {

    private final Executor server;
    private volatile boolean inline;

    MainThreadExecutor(Executor server) {
        this.server = Objects.requireNonNull(server, "server");
    }

    void switchToInline() {
        inline = true;
    }

    boolean isInline() {
        return inline;
    }

    @Override
    public void execute(Runnable task) {
        Objects.requireNonNull(task, "task");
        if (inline) {
            task.run();
        } else {
            server.execute(task);
        }
    }
}
