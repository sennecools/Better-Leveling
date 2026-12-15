package com.betterleveling.runtime;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Player/entity-placed block positions per dimension, bounded LRU; main thread only. */
final class PlacedBlockTracker {

    static final int DEFAULT_CAPACITY_PER_DIMENSION = 100_000;

    private final int capacityPerDimension;
    private final Map<String, LinkedHashMap<Long, Boolean>> dimensions = new HashMap<>();

    PlacedBlockTracker(int capacityPerDimension) {
        if (capacityPerDimension <= 0) {
            throw new IllegalArgumentException("capacityPerDimension must be positive");
        }
        this.capacityPerDimension = capacityPerDimension;
    }

    void record(String dimension, long position) {
        dimensions.computeIfAbsent(dimension, d -> newLru()).put(position, Boolean.TRUE);
    }

    /** Forgets the position and reports whether it had been placed. */
    boolean consume(String dimension, long position) {
        LinkedHashMap<Long, Boolean> positions = dimensions.get(dimension);
        return positions != null && positions.remove(position) != null;
    }

    int size(String dimension) {
        LinkedHashMap<Long, Boolean> positions = dimensions.get(dimension);
        return positions == null ? 0 : positions.size();
    }

    void clear() {
        dimensions.clear();
    }

    private LinkedHashMap<Long, Boolean> newLru() {
        return new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
                return size() > capacityPerDimension;
            }
        };
    }
}
