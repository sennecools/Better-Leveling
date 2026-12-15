//? if fabric {
/*package com.betterleveling.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Spawner;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

// Fabric keeps no spawn reason, so mobs loaded inside a loaded spawner's spawn box are remembered while loaded; main thread only.
final class FabricSpawnerMarks {

    // Spawners and trial spawners place mobs within 4 blocks horizontally and 1 vertically; plus one block of slack.
    private static final int HORIZONTAL = 5;
    private static final int VERTICAL = 2;

    private final Map<ServerLevel, Set<BlockPos>> spawners = new IdentityHashMap<>();
    private final Set<Entity> marked = Collections.newSetFromMap(new IdentityHashMap<>());

    void blockEntityLoaded(BlockEntity blockEntity, ServerLevel level) {
        if (blockEntity instanceof Spawner) {
            spawners.computeIfAbsent(level, ignored -> new HashSet<>()).add(blockEntity.getBlockPos().immutable());
        }
    }

    void blockEntityUnloaded(BlockEntity blockEntity, ServerLevel level) {
        Set<BlockPos> positions = blockEntity instanceof Spawner ? spawners.get(level) : null;
        if (positions != null && positions.remove(blockEntity.getBlockPos()) && positions.isEmpty()) {
            spawners.remove(level);
        }
    }

    void levelUnloaded(ServerLevel level) {
        spawners.remove(level);
    }

    void clear() {
        spawners.clear();
        marked.clear();
    }

    void entityLoaded(Entity entity, ServerLevel level) {
        if (entity instanceof Mob && nearSpawner(level, entity.getX(), entity.getY(), entity.getZ())) {
            marked.add(entity);
        }
    }

    void entityUnloaded(Entity entity) {
        marked.remove(entity);
    }

    boolean marked(Entity entity) {
        return marked.contains(entity);
    }

    private boolean nearSpawner(ServerLevel level, double x, double y, double z) {
        Set<BlockPos> positions = spawners.get(level);
        if (positions == null) {
            return false;
        }
        for (BlockPos spawner : positions) {
            if (Math.abs(x - (spawner.getX() + 0.5)) <= HORIZONTAL
                    && Math.abs(z - (spawner.getZ() + 0.5)) <= HORIZONTAL
                    && Math.abs(y - spawner.getY()) <= VERTICAL) {
                return true;
            }
        }
        return false;
    }
}
*///?}
