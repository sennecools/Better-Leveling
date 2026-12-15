package com.betterleveling.bridge;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Static lookup for listeners registered once per JVM (commands, mixins, integration callbacks). */
public final class ServerContextHolder {

    private static final AtomicReference<ServerContext> CURRENT = new AtomicReference<>();

    private ServerContextHolder() {
    }

    public static Optional<ServerContext> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static ServerContext require() {
        ServerContext context = CURRENT.get();
        if (context == null) {
            throw new IllegalStateException("Better Leveling is not running");
        }
        return context;
    }

    public static void install(ServerContext context) {
        Objects.requireNonNull(context, "context");
        if (!CURRENT.compareAndSet(null, context)) {
            throw new IllegalStateException("a ServerContext is already installed");
        }
    }

    public static boolean clear(ServerContext context) {
        return CURRENT.compareAndSet(Objects.requireNonNull(context, "context"), null);
    }
}
