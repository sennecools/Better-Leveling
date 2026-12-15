package com.betterleveling.bridge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The only MC-to-pure id conversion; ids are ResourceLocation.toString(), e.g. "minecraft:stone". */
public final class GameIds {

    private GameIds() {
    }

    public static String item(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static String item(ItemStack stack) {
        return item(stack.getItem());
    }

    public static String block(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    public static String block(BlockState state) {
        return block(state.getBlock());
    }

    public static String entity(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }
}
