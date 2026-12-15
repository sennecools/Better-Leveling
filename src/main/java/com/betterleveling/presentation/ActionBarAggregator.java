package com.betterleveling.presentation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Sums gains per player over a window that opens at the first gain. */
final class ActionBarAggregator {

    record Summary(UUID player, long xp, long coins, List<String> coinDisplays) {
    }

    private static final class Window {
        private final long openedAt;
        private long xp;
        private long coins;
        private final List<String> coinDisplays = new ArrayList<>();

        private Window(long openedAt) {
            this.openedAt = openedAt;
        }
    }

    private final Map<UUID, Window> windows = new LinkedHashMap<>();

    void addXp(UUID player, long tick, long amount) {
        window(player, tick).xp += amount;
    }

    void addCoins(UUID player, long tick, long amount, String display) {
        Window window = window(player, tick);
        window.coins += amount;
        window.coinDisplays.add(display);
    }

    List<Summary> drain(long tick, int windowTicks) {
        List<Summary> due = new ArrayList<>();
        windows.entrySet().removeIf(entry -> {
            Window window = entry.getValue();
            if (tick - window.openedAt < windowTicks) {
                return false;
            }
            due.add(new Summary(entry.getKey(), window.xp, window.coins, List.copyOf(window.coinDisplays)));
            return true;
        });
        return due;
    }

    void drop(UUID player) {
        windows.remove(player);
    }

    void clear() {
        windows.clear();
    }

    private Window window(UUID player, long tick) {
        return windows.computeIfAbsent(player, ignored -> new Window(tick));
    }
}
