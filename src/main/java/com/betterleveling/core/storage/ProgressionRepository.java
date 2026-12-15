package com.betterleveling.core.storage;

import com.betterleveling.core.progression.ProgressionRecord;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProgressionRepository {

    Optional<ProgressionRecord> find(UUID player);

    /** Ordered by player_uuid text. */
    List<ProgressionRecord> all();

    void upsert(ProgressionRecord record);
}
