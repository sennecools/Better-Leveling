package com.betterleveling.presentation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrailRotationTest {

    private final TrailRotation rotation = new TrailRotation();
    private final UUID a = new UUID(0, 1);
    private final UUID b = new UUID(0, 2);
    private final UUID c = new UUID(0, 3);

    @Test
    void takesTurnsWithinTheBatchLimit() {
        rotation.set(a, true);
        rotation.set(b, true);
        rotation.set(c, true);
        rotation.set(a, true);

        assertEquals(List.of(a, b), rotation.next(2));
        assertEquals(List.of(c, a), rotation.next(2));
        rotation.set(b, false);
        assertEquals(List.of(c, a), rotation.next(5));
    }

    @Test
    void puffsOnlyAfterMoving() {
        assertTrue(rotation.puff(a, "minecraft:overworld", 0, 64, 0));
        assertFalse(rotation.puff(a, "minecraft:overworld", 0.05, 64, 0));
        assertTrue(rotation.puff(a, "minecraft:overworld", 0.11, 64, 0));
        assertTrue(rotation.puff(a, "minecraft:the_nether", 0.11, 64, 0));

        rotation.remove(a);
        assertTrue(rotation.puff(a, "minecraft:the_nether", 0.11, 64, 0));
    }
}
