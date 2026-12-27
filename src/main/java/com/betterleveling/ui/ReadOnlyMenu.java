package com.betterleveling.ui;

import com.betterleveling.bridge.ServerContext;
import com.betterleveling.bridge.ServerContextHolder;
import com.betterleveling.core.service.ActionResult;
import com.betterleveling.core.service.PlayerSnapshot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** A chest screen whose items are buttons: nothing can be moved in, out or inside it. */
abstract class ReadOnlyMenu extends ChestMenu {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReadOnlyMenu.class);
    private static final int REFRESH_TICKS = 20;

    protected final ServerContext context;
    protected final ServerPlayer viewer;
    protected final ConfirmGate confirm = new ConfirmGate(6, 100);
    private final MenuAccess access;
    private final MenuScreen screen;
    private final Map<Integer, Runnable> buttons = new HashMap<>();
    private boolean busy;
    private int renderedAt;

    ReadOnlyMenu(MenuType<?> type, int rows, int containerId, Inventory inventory, ServerContext context,
                 ServerPlayer viewer, MenuAccess access, MenuScreen screen) {
        super(type, containerId, inventory, new SimpleContainer(rows * MenuLayout.ROW), rows);
        LockedSlot.lock(this);
        this.context = context;
        this.viewer = viewer;
        this.access = access;
        this.screen = screen;
    }

    protected abstract void draw(PlayerSnapshot snapshot);

    final void render() {
        renderedAt = context.server().getTickCount();
        buttons.clear();
        getContainer().clearContent();
        snapshot().ifPresent(this::draw);
    }

    protected final Optional<PlayerSnapshot> snapshot() {
        return context.leveling().snapshot(viewer.getUUID());
    }

    protected final long tick() {
        return context.server().getTickCount();
    }

    protected final void put(int slot, ItemStack icon) {
        getContainer().setItem(slot, icon);
    }

    protected final void button(int slot, ItemStack icon, Runnable action) {
        put(slot, icon);
        buttons.put(slot, action);
    }

    protected final boolean allowed(MenuScreen target) {
        return access.allowed(viewer, target);
    }

    protected final void navigate(int slot, ItemStack icon, MenuScreen target) {
        button(slot, icon, () -> later(() -> {
            if (allowed(target)) {
                Menus.open(viewer, target, access);
            }
        }));
    }

    protected final void backButton(int slot) {
        if (allowed(MenuScreen.OVERVIEW)) {
            navigate(slot, Icons.of(Items.ARROW, Icons.text("Back", Icons.WHITE), List.of()), MenuScreen.OVERVIEW);
        }
    }

    protected final void message(String text, int rgb) {
        viewer.sendSystemMessage(Icons.text(text, rgb));
    }

    /** Runs one service action at a time and redraws only if this viewer still has this menu open. */
    protected final void submit(CompletableFuture<ActionResult> action, String success) {
        busy = true;
        confirm.reset();
        action.whenComplete((result, error) -> {
            busy = false;
            if (viewer.hasDisconnected() || context.server().getPlayerList().getPlayer(viewer.getUUID()) != viewer) {
                return;
            }
            if (error != null) {
                LOGGER.error("Menu action failed for {}", viewer.getUUID(), error);
                message(ResultMessages.describe(ActionResult.FAILED), Icons.RED);
            } else if (result == ActionResult.SUCCESS) {
                message(success, Icons.GREEN);
            } else {
                message(ResultMessages.describe(result), Icons.RED);
            }
            if (viewer.containerMenu == this && live()) {
                render();
            }
        });
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        // The offhand is not part of this menu, so a predicted offhand swap is only undone by an inventory resync.
        if (type == ClickType.SWAP && button == Inventory.SLOT_OFFHAND) {
            viewer.inventoryMenu.sendAllDataToRemote();
        }
        if (type != ClickType.PICKUP || (button != 0 && button != 1) || player != viewer || busy) {
            return;
        }
        Runnable action = buttons.get(slotId);
        if (action == null) {
            return;
        }
        if (!live() || !allowed(screen)) {
            later(viewer::closeContainer);
            return;
        }
        action.run();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public void broadcastChanges() {
        if (live() && tick() - renderedAt >= REFRESH_TICKS) {
            render();
        }
        super.broadcastChanges();
    }

    private boolean live() {
        return ServerContextHolder.current().orElse(null) == context;
    }

    // Swapping menus inside a click packet would apply its slot predictions to the new menu.
    private void later(Runnable task) {
        MinecraftServer server = context.server();
        TickTask queued = new TickTask(server.getTickCount(), () -> {
            if (viewer.containerMenu == this && !viewer.hasDisconnected()) {
                task.run();
            }
        });
        //? if >=1.21.2 {
        /*server.schedule(queued);
        *///?} else {
        server.tell(queued);
        //?}
    }
}
