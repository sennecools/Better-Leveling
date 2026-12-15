package com.betterleveling.command;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BetterLevelingCommandsTest {

    private static final UUID ONLINE = new UUID(0, 1);
    private static final UUID KNOWN = new UUID(0, 2);

    @Test
    void prefersTheOnlinePlayer() {
        assertEquals(Optional.of(ONLINE), BetterLevelingCommands.resolve("alex",
                name -> Optional.of(ONLINE), name -> Optional.of(KNOWN)));
    }

    @Test
    void fallsBackToTheLastKnownName() {
        assertEquals(Optional.of(KNOWN), BetterLevelingCommands.resolve("alex",
                name -> Optional.empty(), name -> Optional.of(KNOWN)));
        assertEquals(Optional.empty(), BetterLevelingCommands.resolve("alex",
                name -> Optional.empty(), name -> Optional.empty()));
    }
}
