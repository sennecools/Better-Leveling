package com.betterleveling.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlacedBlockTrackerTest {

    @Test
    void consumeReportsPlacedOnceAndIsPerDimension() {
        PlacedBlockTracker tracker = new PlacedBlockTracker(10);
        tracker.record("minecraft:overworld", 42L);
        assertFalse(tracker.consume("minecraft:the_nether", 42L));
        assertTrue(tracker.consume("minecraft:overworld", 42L));
        assertFalse(tracker.consume("minecraft:overworld", 42L));
    }

    @Test
    void evictsLeastRecentlyUsedBeyondCapacity() {
        PlacedBlockTracker tracker = new PlacedBlockTracker(3);
        tracker.record("d", 1L);
        tracker.record("d", 2L);
        tracker.record("d", 3L);
        tracker.record("d", 1L);
        tracker.record("d", 4L);
        assertEquals(3, tracker.size("d"));
        assertFalse(tracker.consume("d", 2L));
        assertTrue(tracker.consume("d", 1L));
        assertTrue(tracker.consume("d", 3L));
        assertTrue(tracker.consume("d", 4L));
    }

    @Test
    void capacityIsPerDimensionAndClearForgetsAll() {
        PlacedBlockTracker tracker = new PlacedBlockTracker(1);
        tracker.record("a", 1L);
        tracker.record("b", 1L);
        assertEquals(1, tracker.size("a"));
        assertEquals(1, tracker.size("b"));
        tracker.clear();
        assertEquals(0, tracker.size("a"));
    }

    @Test
    void rejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new PlacedBlockTracker(0));
    }
}
