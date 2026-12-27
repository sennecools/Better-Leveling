package com.betterleveling.ui;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A slot that only shows its item: nothing takes it out or puts another one in, also not without a menu click. */
final class LockedSlot extends Slot {
    private LockedSlot(Slot shown) {
        super(shown.container, shown.getContainerSlot(), shown.x, shown.y);
        index = shown.index;
    }

    /** Locks every slot of a menu except those of the player's own inventory. */
    static void lock(AbstractContainerMenu menu) {
        menu.slots.replaceAll(slot -> slot.container instanceof Inventory ? slot : new LockedSlot(slot));
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public ItemStack remove(int amount) {
        return ItemStack.EMPTY;
    }
}
