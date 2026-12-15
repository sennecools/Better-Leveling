package com.betterleveling.ui;

import java.util.Objects;

/** Two-click confirmation; the minimum delay keeps a double-click from confirming. */
final class ConfirmGate {

    private final long minTicks;
    private final long maxTicks;
    private Object armed;
    private long armedAt;

    ConfirmGate(long minTicks, long maxTicks) {
        this.minTicks = minTicks;
        this.maxTicks = maxTicks;
    }

    boolean press(Object offer, long tick) {
        Objects.requireNonNull(offer, "offer");
        if (armed(offer, tick)) {
            if (tick - armedAt < minTicks) {
                return false;
            }
            reset();
            return true;
        }
        armed = offer;
        armedAt = tick;
        return false;
    }

    boolean armed(Object offer, long tick) {
        return offer.equals(armed) && tick - armedAt <= maxTicks;
    }

    void reset() {
        armed = null;
    }
}
