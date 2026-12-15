package com.betterleveling.runtime;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntegrationGateTest {

    private final AtomicInteger wired = new AtomicInteger();
    private final IntegrationGate gate = new IntegrationGate(Set.of("present")::contains);

    private Supplier<Optional<String>> wiring(Optional<String> result) {
        return () -> {
            wired.incrementAndGet();
            return result;
        };
    }

    @Test
    void disabledNeverTouchesWiring() {
        assertTrue(gate.wire("x", false, "present", wiring(Optional.of("w"))).isEmpty());
        assertEquals(0, wired.get());
    }

    @Test
    void missingModNeverTouchesWiring() {
        assertTrue(gate.wire("x", true, "absent", wiring(Optional.of("w"))).isEmpty());
        assertEquals(0, wired.get());
    }

    @Test
    void enabledAndLoadedWires() {
        assertEquals(Optional.of("w"), gate.wire("x", true, "present", wiring(Optional.of("w"))));
        assertEquals(1, wired.get());
    }

    @Test
    void failedWiringIsInactive() {
        assertTrue(gate.wire("x", true, "present", wiring(Optional.empty())).isEmpty());
        assertTrue(gate.wire("x", true, "present", () -> {
            throw new IllegalStateException("reflection failed");
        }).isEmpty());
        assertTrue(gate.wire("x", true, "present", () -> {
            throw new NoClassDefFoundError("dev/ftb/Missing");
        }).isEmpty());
    }
}
