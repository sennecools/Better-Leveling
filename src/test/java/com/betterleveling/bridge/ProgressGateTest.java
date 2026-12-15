package com.betterleveling.bridge;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProgressGateTest {

    @Test
    void survivalAndAdventureCount() {
        assertEquals(Optional.empty(), ProgressGate.pausedNotice("survival"));
        assertEquals(Optional.empty(), ProgressGate.pausedNotice("adventure"));
    }

    @Test
    void creativeAndSpectatorArePausedWithAVisibleReason() {
        assertEquals(Optional.of("Progress paused: Creative mode"), ProgressGate.pausedNotice("creative"));
        assertEquals(Optional.of("Progress paused: Spectator mode"), ProgressGate.pausedNotice("SPECTATOR"));
    }
}
