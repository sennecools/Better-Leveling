package com.betterleveling.presentation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Round-robin over trail wearers plus the position of each one's last puff. */
final class TrailRotation {

    private static final double MIN_MOVE_SQUARED = 0.01;

    private record Puff(String dimension, double x, double y, double z) {
    }

    private final LinkedHashSet<UUID> wearers = new LinkedHashSet<>();
    private final Map<UUID, Puff> lastPuffs = new HashMap<>();

    void set(UUID player, boolean wearing) {
        if (wearing) {
            wearers.add(player);
        } else {
            remove(player);
        }
    }

    List<UUID> next(int max) {
        List<UUID> batch = new ArrayList<>(Math.min(max, wearers.size()));
        for (UUID player : wearers) {
            if (batch.size() == max) {
                break;
            }
            batch.add(player);
        }
        batch.forEach(player -> {
            wearers.remove(player);
            wearers.add(player);
        });
        return batch;
    }

    /** True and remembered when the player moved since their last puff. */
    boolean puff(UUID player, String dimension, double x, double y, double z) {
        Puff last = lastPuffs.get(player);
        if (last != null && last.dimension().equals(dimension)) {
            double dx = x - last.x();
            double dy = y - last.y();
            double dz = z - last.z();
            if (dx * dx + dy * dy + dz * dz < MIN_MOVE_SQUARED) {
                return false;
            }
        }
        lastPuffs.put(player, new Puff(dimension, x, y, z));
        return true;
    }

    void remove(UUID player) {
        wearers.remove(player);
        lastPuffs.remove(player);
    }

    void clear() {
        wearers.clear();
        lastPuffs.clear();
    }
}
