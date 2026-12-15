package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

import java.time.Duration;

public record StorageSettings(int queueCapacity, long busyTimeoutMillis, long shutdownTimeoutMillis,
                              long slowOperationWarnMillis, int ledgerRetentionDays) {

    public StorageSettings {
        Checks.range(queueCapacity, 16, 65_536, "queueCapacity");
        Checks.positive(busyTimeoutMillis, "busyTimeoutMillis");
        Checks.positive(shutdownTimeoutMillis, "shutdownTimeoutMillis");
        Checks.positive(slowOperationWarnMillis, "slowOperationWarnMillis");
        Checks.range(ledgerRetentionDays, 1, 3650, "ledgerRetentionDays");
    }

    public Duration shutdownTimeout() {
        return Duration.ofMillis(shutdownTimeoutMillis);
    }

    public static StorageSettings defaults() {
        return new StorageSettings(1024, 5_000, 10_000, 250, 30);
    }
}
