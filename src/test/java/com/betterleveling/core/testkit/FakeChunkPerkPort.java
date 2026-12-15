package com.betterleveling.core.testkit;

import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.ChunkPerkPort;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Players without data read empty; failWrites makes write return false. */
public final class FakeChunkPerkPort implements ChunkPerkPort {

    private final Map<UUID, ChunkExtras> values = new HashMap<>();
    private boolean failWrites;

    public FakeChunkPerkPort set(UUID player, ChunkExtras extras) {
        values.put(player, extras);
        return this;
    }

    public FakeChunkPerkPort failWrites(boolean fail) {
        this.failWrites = fail;
        return this;
    }

    @Override
    public Optional<ChunkExtras> read(UUID player) {
        return Optional.ofNullable(values.get(player));
    }

    @Override
    public boolean write(UUID player, ChunkExtras extras) {
        if (failWrites || !values.containsKey(player)) {
            return false;
        }
        values.put(player, extras);
        return true;
    }
}
