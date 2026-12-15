//? if fabric {
/*package com.betterleveling.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.function.LongConsumer;

// Fabric has no committed-placement event: blocks around a block use are compared before and after the use runs.
final class FabricPlacementProbe {

    private static final int RADIUS = 1;
    private static final int SIDE = 2 * RADIUS + 1;

    private final ServerLevel level;
    private final BlockPos target;
    private final BlockState[] before = new BlockState[SIDE * SIDE * SIDE];

    private FabricPlacementProbe(ServerLevel level, BlockHitResult hit) {
        this.level = level;
        this.target = hit.getBlockPos().relative(hit.getDirection());
        for (int i = 0; i < before.length; i++) {
            before[i] = stateAt(position(i));
        }
    }

    static FabricPlacementProbe capture(ServerLevel level, BlockHitResult hit) {
        return new FabricPlacementProbe(level, hit);
    }

    // Only a different block counts as placed; same-block state changes (doors, levers, slabs) are ignored.
    void forEachPlaced(LongConsumer placed) {
        for (int i = 0; i < before.length; i++) {
            BlockPos pos = position(i);
            BlockState was = before[i];
            BlockState now = stateAt(pos);
            if (was != null && now != null && !now.isAir() && !now.is(was.getBlock())) {
                placed.accept(pos.asLong());
            }
        }
    }

    private BlockPos position(int index) {
        return target.offset(index % SIDE - RADIUS, index / SIDE % SIDE - RADIUS, index / (SIDE * SIDE) - RADIUS);
    }

    private BlockState stateAt(BlockPos pos) {
        return level.isLoaded(pos) ? level.getBlockState(pos) : null;
    }
}
*///?}
