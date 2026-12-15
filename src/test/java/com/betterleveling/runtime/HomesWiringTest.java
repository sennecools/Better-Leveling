package com.betterleveling.runtime;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomesWiringTest {

    @Test
    void loadsTargetBeforeReadingMixinFlag() {
        List<String> order = new ArrayList<>();
        boolean wired = HomesWiring.create(name -> order.add("load " + name), () -> {
            order.add("applied?");
            return true;
        }).isPresent();
        assertTrue(wired);
        assertEquals(List.of("load " + HomesWiring.TARGET_CLASS, "applied?"), order);
    }

    @Test
    void inactiveWhenMixinNotApplied() {
        assertFalse(HomesWiring.create(name -> { }, () -> false).isPresent());
    }

    @Test
    void inactiveWhenTargetMissing() {
        assertFalse(HomesWiring.create(name -> {
            throw new ClassNotFoundException(name);
        }, () -> {
            throw new AssertionError("flag must not be read");
        }).isPresent());
    }
}
