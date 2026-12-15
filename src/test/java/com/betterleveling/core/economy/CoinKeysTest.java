package com.betterleveling.core.economy;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoinKeysTest {

    private static final UUID P = UUID.fromString("0f0e0d0c-0b0a-0908-0706-050403020100");

    @Test
    void keysAreStableAndValid() {
        assertEquals("betterleveling:milestone:0f0e0d0c-0b0a-0908-0706-050403020100:10", CoinKeys.milestone(P, 10));
        assertEquals("betterleveling:challenge:0f0e0d0c-0b0a-0908-0706-050403020100:2026-12-15:3",
                CoinKeys.challenge(P, LocalDate.of(2026, 12, 15), 3));
        String refund = CoinKeys.refund(CoinKeys.purchase(P));
        assertTrue(refund.endsWith(":refund"));
        assertTrue(refund.length() <= 120);
    }
}
