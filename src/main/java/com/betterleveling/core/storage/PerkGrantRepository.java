package com.betterleveling.core.storage;

import com.betterleveling.core.perk.PerkGrantRecord;

import java.util.Optional;
import java.util.UUID;

public interface PerkGrantRepository {

    Optional<PerkGrantRecord> find(UUID player);

    void upsert(PerkGrantRecord record);
}
