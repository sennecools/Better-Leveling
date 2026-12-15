//? if fabric {
/*package com.betterleveling.runtime;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Fabric has no craft or pickup event, so both are read as deltas of the vanilla item stats; main thread only.
final class FabricStatWatch {

    private static final int SAMPLE_PERIOD_TICKS = 20;
    private static final double THROWN_SCAN_RADIUS = 16.0;

    @FunctionalInterface
    interface ItemCountSink {
        void accept(ServerPlayer player, Item item, int count);
    }

    private final ItemCountSink crafted;
    private final ItemCountSink pickedUp;
    private final Map<UUID, Watch> watches = new HashMap<>();
    private Catalog catalog;

    FabricStatWatch(ItemCountSink crafted, ItemCountSink pickedUp) {
        this.crafted = crafted;
        this.pickedUp = pickedUp;
    }

    void start(ServerPlayer player) {
        if (catalog == null) {
            catalog = new Catalog();
        }
        watches.put(player.getUUID(), new Watch(catalog, player));
        trackThrownNear(player);
    }

    void stop(UUID player) {
        watches.remove(player);
    }

    void clear() {
        watches.clear();
        catalog = null;
    }

    // Samples whenever the open menu changes, so a craft is attributed to the menu it happened in, else once a second.
    void tick(ServerPlayer player, int tick) {
        Watch watch = watches.get(player.getUUID());
        if (watch == null) {
            start(player);
        } else if (player.containerMenu != watch.menu || (tick + watch.phase) % SAMPLE_PERIOD_TICKS == 0) {
            sample(player, watch);
        }
    }

    void trackThrown(ItemEntity item) {
        Entity owner = item.getOwner();
        Watch watch = owner instanceof ServerPlayer ? watches.get(owner.getUUID()) : null;
        if (watch != null) {
            watch.thrown.putIfAbsent(item, new Thrown(item));
        }
    }

    // Covers items thrown before a relog or dimension change, which load while their thrower is absent.
    void trackThrownNear(ServerPlayer player) {
        Watch watch = watches.get(player.getUUID());
        if (watch == null) {
            return;
        }
        AABB area = player.getBoundingBox().inflate(THROWN_SCAN_RADIUS);
        UUID id = player.getUUID();
        for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, area,
                candidate -> candidate.getOwner() != null && id.equals(candidate.getOwner().getUUID()))) {
            watch.thrown.putIfAbsent(item, new Thrown(item));
        }
    }

    private void sample(ServerPlayer player, Watch watch) {
        Map<Item, Integer> ownTaken = takenFromOwnThrows(watch);
        boolean craftingMenu = watch.craftingMenu;
        Catalog items = watch.catalog;
        ServerStatsCounter stats = player.getStats();
        for (int i = 0; i < items.items.length; i++) {
            int craftedNow = stats.getValue(items.crafted[i]);
            int craftedDelta = craftedNow - watch.crafted[i];
            watch.crafted[i] = craftedNow;
            int pickedNow = stats.getValue(items.pickedUp[i]);
            int pickedDelta = pickedNow - watch.pickedUp[i];
            watch.pickedUp[i] = pickedNow;
            if (craftingMenu && craftedDelta > 0) {
                crafted.accept(player, items.items[i], craftedDelta);
            }
            if (pickedDelta > 0) {
                int counted = pickedDelta - Math.min(pickedDelta, ownTaken.getOrDefault(items.items[i], 0));
                if (counted > 0) {
                    pickedUp.accept(player, items.items[i], counted);
                }
            }
        }
        watch.observe(player.containerMenu);
    }

    // What left the player's own thrown stacks since the last sample; a discard is a pickup, merge or despawn.
    private static Map<Item, Integer> takenFromOwnThrows(Watch watch) {
        Map<Item, Integer> taken = new HashMap<>();
        Iterator<Thrown> iterator = watch.thrown.values().iterator();
        while (iterator.hasNext()) {
            Thrown thrown = iterator.next();
            ItemEntity entity = thrown.entity;
            if (entity.isRemoved()) {
                iterator.remove();
                if (entity.getRemovalReason() == Entity.RemovalReason.DISCARDED) {
                    taken.merge(thrown.item, thrown.count, Integer::sum);
                }
                continue;
            }
            int now = entity.getItem().getCount();
            if (now < thrown.count) {
                // Vanilla credits the pre-pickup count even when only part of the stack fits.
                taken.merge(thrown.item, thrown.count, Integer::sum);
            }
            thrown.count = now;
        }
        return taken;
    }

    private static boolean hasResultSlot(AbstractContainerMenu menu) {
        for (Slot slot : menu.slots) {
            if (slot instanceof ResultSlot) {
                return true;
            }
        }
        return false;
    }

    private static final class Catalog {
        final Item[] items;
        final Stat<?>[] crafted;
        final Stat<?>[] pickedUp;

        Catalog() {
            List<Item> all = new ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                all.add(item);
            }
            items = all.toArray(new Item[0]);
            crafted = new Stat<?>[items.length];
            pickedUp = new Stat<?>[items.length];
            for (int i = 0; i < items.length; i++) {
                crafted[i] = Stats.ITEM_CRAFTED.get(items[i]);
                pickedUp[i] = Stats.ITEM_PICKED_UP.get(items[i]);
            }
        }
    }

    private static final class Watch {
        final Catalog catalog;
        final int phase;
        final int[] crafted;
        final int[] pickedUp;
        final Map<ItemEntity, Thrown> thrown = new IdentityHashMap<>();
        AbstractContainerMenu menu;
        boolean craftingMenu;

        Watch(Catalog catalog, ServerPlayer player) {
            this.catalog = catalog;
            this.phase = Math.floorMod(player.getUUID().hashCode(), SAMPLE_PERIOD_TICKS);
            this.crafted = new int[catalog.items.length];
            this.pickedUp = new int[catalog.items.length];
            ServerStatsCounter stats = player.getStats();
            for (int i = 0; i < catalog.items.length; i++) {
                crafted[i] = stats.getValue(catalog.crafted[i]);
                pickedUp[i] = stats.getValue(catalog.pickedUp[i]);
            }
            observe(player.containerMenu);
        }

        void observe(AbstractContainerMenu current) {
            menu = current;
            craftingMenu = hasResultSlot(current);
        }
    }

    private static final class Thrown {
        final ItemEntity entity;
        final Item item;
        int count;

        Thrown(ItemEntity entity) {
            this.entity = entity;
            this.item = entity.getItem().getItem();
            this.count = entity.getItem().getCount();
        }
    }
}
*///?}
