package com.betterleveling.runtime;

import com.betterleveling.core.config.ActiveTimeXp;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActivityTrackerTest {

    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final ActiveTimeXp CONFIG = new ActiveTimeXp(1, 5, 30);

    private final ActivityTracker tracker = new ActivityTracker();

    private int look(long second) {
        return tracker.sample(PLAYER, second, second, 0, true, CONFIG);
    }

    private int still(long second) {
        return tracker.sample(PLAYER, second, 0, 0, true, CONFIG);
    }

    @Test
    void emitsOneIntervalPerSixtyActiveSeconds() {
        still(0);
        int emitted = 0;
        for (long s = 1; s <= 180; s++) {
            emitted += look(s);
        }
        assertEquals(3, emitted);
    }

    @Test
    void positionChangesAloneNeverCount() {
        int emitted = 0;
        for (long s = 0; s <= 600; s++) {
            emitted += still(s);
        }
        assertEquals(0, emitted, "a player carried by a water stream without input earns nothing");
    }

    @Test
    void noCreditBeforeFirstInputAfterJoinOrReconnect() {
        for (int session = 0; session < 3; session++) {
            int emitted = 0;
            for (long s = 0; s <= 120; s++) {
                emitted += still(s);
            }
            assertEquals(0, emitted, "idle reconnects never earn time");
            tracker.remove(PLAYER);
        }
        still(0);
        tracker.markActive(PLAYER);
        int emitted = 0;
        for (long s = 1; s <= 600; s++) {
            emitted += still(s);
        }
        assertEquals(0, emitted, "one input buys at most the timeout window, not a full interval");
    }

    @Test
    void creditStopsOnceInputStopsForTheTimeout() {
        still(0);
        for (long s = 1; s <= 59; s++) {
            look(s);
        }
        int emitted = 0;
        for (long s = 60; s <= 200; s++) {
            emitted += tracker.sample(PLAYER, s, 59, 0, true, CONFIG);
        }
        assertEquals(1, emitted, "the 60th active second falls inside the timeout window");
    }

    @Test
    void periodicInteractionKeepsCounting() {
        still(0);
        int emitted = 0;
        for (long s = 1; s <= 120; s++) {
            if (s % 20 == 0) {
                tracker.markActive(PLAYER);
            }
            emitted += still(s);
        }
        assertEquals(1, emitted, "credit starts at the first interaction (second 20)");
    }

    @Test
    void interactionBeforeTheFirstSampleCounts() {
        tracker.markActive(PLAYER);
        int emitted = 0;
        for (long s = 0; s < 60; s++) {
            emitted += look(s);
        }
        assertEquals(1, emitted);
    }

    @Test
    void ineligibleSecondsAreNotCounted() {
        still(0);
        int emitted = 0;
        for (long s = 1; s <= 120; s++) {
            emitted += tracker.sample(PLAYER, s, s, 0, s > 60, CONFIG);
        }
        assertEquals(1, emitted);
    }

    @Test
    void removeAndClearDropState() {
        look(1);
        tracker.markActive(UUID.randomUUID());
        assertEquals(2, tracker.tracked());
        tracker.remove(PLAYER);
        assertEquals(1, tracker.tracked());
        tracker.clear();
        assertEquals(0, tracker.tracked());
    }
}
