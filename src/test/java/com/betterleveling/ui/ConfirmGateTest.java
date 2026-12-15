package com.betterleveling.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfirmGateTest {

    private final ConfirmGate gate = new ConfirmGate(6, 100);

    @Test
    void confirmsOnlyOnADeliberateSecondClick() {
        assertFalse(gate.press("a", 10));
        assertFalse(gate.press("a", 12));
        assertTrue(gate.armed("a", 12));
        assertTrue(gate.press("a", 16));
        assertFalse(gate.armed("a", 16));
    }

    @Test
    void anotherOfferReplacesTheArmedOne() {
        gate.press("a", 0);
        assertFalse(gate.press("b", 20));
        assertFalse(gate.press("a", 40));
    }

    @Test
    void expiredConfirmationRearms() {
        gate.press("a", 0);
        assertFalse(gate.press("a", 101));
        assertTrue(gate.press("a", 110));
    }

    @Test
    void resetDisarms() {
        gate.press("a", 0);
        gate.reset();
        assertFalse(gate.press("a", 10));
    }
}
