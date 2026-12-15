package com.betterleveling.integration.perks;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HomeLimitHookTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @AfterEach
    void tearDown() {
        HomeLimitHook.clear();
    }

    @Test
    void zeroWhenNotInstalled() {
        assertEquals(0, HomeLimitHook.bonus(P));
    }

    @Test
    void returnsInstalledBonusUntilCleared() {
        HomeLimitHook.install(uuid -> uuid.equals(P) ? 3 : 0);
        assertEquals(3, HomeLimitHook.bonus(P));
        HomeLimitHook.clear();
        assertEquals(0, HomeLimitHook.bonus(P));
    }

    @Test
    void neverThrowsAndNeverNegative() {
        HomeLimitHook.install(uuid -> {
            throw new IllegalStateException("boom");
        });
        assertEquals(0, HomeLimitHook.bonus(P));
        HomeLimitHook.install(uuid -> -5);
        assertEquals(0, HomeLimitHook.bonus(P));
        assertEquals(0, HomeLimitHook.bonus(null));
    }
}
