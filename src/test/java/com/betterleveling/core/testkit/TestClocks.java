package com.betterleveling.core.testkit;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

public final class TestClocks {

    public static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
    public static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private TestClocks() {
    }

    public static Clock fixed() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    public static Clock fixed(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }
}
