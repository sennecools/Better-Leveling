package com.betterleveling.runtime;

import com.betterleveling.core.config.ActiveTimeXp;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** §13.4 anti-AFK, main thread, once per second; only rotation or interaction counts, never position changes. */
final class ActivityTracker {

    private static final float ROTATION_EPSILON = 1.0e-3f;

    private final Map<UUID, State> states = new HashMap<>();

    void markActive(UUID player) {
        states.computeIfAbsent(player, p -> new State()).interacted = true;
    }

    /** Records one second for the player; returns the minutes of a completed interval, else 0. */
    int sample(UUID player, long second, float yaw, float pitch, boolean eligible, ActiveTimeXp config) {
        State state = states.computeIfAbsent(player, p -> new State());
        boolean rotated = state.hasBaseline && rotated(state, yaw, pitch);
        if (state.interacted || rotated) {
            state.everActive = true;
            state.lastActiveSecond = second;
        }
        state.interacted = false;
        state.hasBaseline = true;
        state.yaw = yaw;
        state.pitch = pitch;
        if (!eligible || !state.everActive || second - state.lastActiveSecond >= config.afkTimeoutSeconds()) {
            return 0;
        }
        state.activeSeconds++;
        int intervalSeconds = config.intervalMinutes() * 60;
        if (state.activeSeconds < intervalSeconds) {
            return 0;
        }
        state.activeSeconds -= intervalSeconds;
        return config.intervalMinutes();
    }

    void remove(UUID player) {
        states.remove(player);
    }

    void clear() {
        states.clear();
    }

    int tracked() {
        return states.size();
    }

    private static boolean rotated(State s, float yaw, float pitch) {
        return Math.abs(yaw - s.yaw) > ROTATION_EPSILON || Math.abs(pitch - s.pitch) > ROTATION_EPSILON;
    }

    private static final class State {
        boolean hasBaseline;
        boolean interacted;
        boolean everActive;
        long lastActiveSecond;
        long activeSeconds;
        float yaw;
        float pitch;
    }
}
