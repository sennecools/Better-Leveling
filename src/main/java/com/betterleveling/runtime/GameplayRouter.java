package com.betterleveling.runtime;

import com.betterleveling.bridge.GameIds;
import com.betterleveling.core.config.ActiveTimeXp;
import com.betterleveling.core.event.GameplayEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** §13.4: turns NeoForge game events into GameplayEvents on the main thread, with anti-AFK and anti-farm checks. */
final class GameplayRouter {

    private static final int TICKS_PER_SECOND = 20;

    private final Supplier<BetterLevelingRuntime> runtime;
    private final ActivityTracker activity = new ActivityTracker();
    private final PlacedBlockTracker placed =
            new PlacedBlockTracker(PlacedBlockTracker.DEFAULT_CAPACITY_PER_DIMENSION);

    GameplayRouter(Supplier<BetterLevelingRuntime> runtime) {
        this.runtime = runtime;
    }

    void register(IEventBus bus) {
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, this::onLogin);
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, this::onLogout);
        bus.addListener(ServerTickEvent.Post.class, this::onServerTick);
        bus.addListener(PlayerEvent.ItemCraftedEvent.class, this::onCrafted);
        bus.addListener(ItemEntityPickupEvent.Post.class, this::onPickup);
        bus.addListener(EventPriority.LOWEST, false, BlockEvent.BreakEvent.class, this::onBreak);
        bus.addListener(EventPriority.LOWEST, false, BlockEvent.EntityPlaceEvent.class, this::onPlace);
        bus.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, this::onDeath);
        bus.addListener(ServerChatEvent.class, e -> markActive(e.getPlayer()));
        bus.addListener(AttackEntityEvent.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.LeftClickBlock.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.EntityInteract.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.EntityInteractSpecific.class, e -> markActive(e.getEntity()));
    }

    /** Transient state never outlives a server run. */
    void reset() {
        activity.clear();
        placed.clear();
    }

    private void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        BetterLevelingRuntime rt = runtime.get();
        if (rt == null || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        rt.dispatch(new GameplayEvent.PlayerJoined(player.getUUID(), player.getGameProfile().getName()));
    }

    private void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        activity.remove(player.getUUID());
        BetterLevelingRuntime rt = runtime.get();
        if (rt != null) {
            rt.dispatch(new GameplayEvent.PlayerLeft(player.getUUID()));
        }
    }

    private void onServerTick(ServerTickEvent.Post event) {
        BetterLevelingRuntime rt = runtime.get();
        if (rt == null) {
            return;
        }
        MinecraftServer server = event.getServer();
        rt.tick();
        int tick = server.getTickCount();
        if (tick % TICKS_PER_SECOND == 0) {
            accountActivity(rt, server, tick / TICKS_PER_SECOND);
        }
    }

    private void accountActivity(BetterLevelingRuntime rt, MinecraftServer server, long second) {
        ActiveTimeXp config = rt.rules().config().xp().activeTime();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player instanceof FakePlayer) {
                continue;
            }
            int minutes = activity.sample(player.getUUID(), second, player.getYRot(), player.getXRot(),
                    eligible(player), config);
            if (minutes > 0) {
                rt.dispatch(new GameplayEvent.ActivePlaytime(player.getUUID(), minutes));
            }
        }
    }

    private void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        ItemStack crafted = event.getCrafting();
        ServerPlayer player = realPlayer(event.getEntity());
        if (player == null || crafted.isEmpty()) {
            return;
        }
        activity.markActive(player.getUUID());
        emitIfEligible(player, new GameplayEvent.ItemCrafted(player.getUUID(), GameIds.item(crafted),
                crafted.getCount()));
    }

    private void onPickup(ItemEntityPickupEvent.Post event) {
        ServerPlayer player = realPlayer(event.getPlayer());
        if (player == null) {
            return;
        }
        ItemStack original = event.getOriginalStack();
        int picked = original.getCount() - event.getCurrentStack().getCount();
        if (original.isEmpty() || picked <= 0 || threwItself(player, event.getItemEntity().getOwner())) {
            return;
        }
        emitIfEligible(player, new GameplayEvent.ItemObtained(player.getUUID(), GameIds.item(original), picked));
    }

    private void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        boolean wasPlaced = placed.consume(dimension(level), event.getPos().asLong());
        ServerPlayer player = realPlayer(event.getPlayer());
        if (player == null) {
            return;
        }
        activity.markActive(player.getUUID());
        BlockState state = event.getState();
        if (!wasPlaced && !state.isAir()) {
            emitIfEligible(player, new GameplayEvent.BlockMined(player.getUUID(), GameIds.block(state)));
        }
    }

    private void onPlace(BlockEvent.EntityPlaceEvent event) {
        LevelAccessor accessor = event.getLevel();
        if (!(accessor instanceof ServerLevel level) || runtime.get() == null) {
            return;
        }
        String dimension = dimension(level);
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (BlockSnapshot snapshot : multi.getReplacedBlockSnapshots()) {
                placed.record(dimension, snapshot.getPos().asLong());
            }
        } else {
            placed.record(dimension, event.getPos().asLong());
        }
        markActive(event.getEntity());
    }

    private void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim instanceof Player || victim.level().isClientSide()) {
            return;
        }
        ServerPlayer killer = realPlayer(event.getSource().getEntity());
        if (killer == null || spawnerSpawned(victim)) {
            return;
        }
        boolean hostile = victim.getType().getCategory() == MobCategory.MONSTER;
        emitIfEligible(killer, new GameplayEvent.MobKilled(killer.getUUID(), GameIds.entity(victim.getType()),
                hostile));
    }

    private void markActive(Entity entity) {
        ServerPlayer player = realPlayer(entity);
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        MinecraftServer server = player.getServer();
        if (server == null || server.isSameThread()) {
            activity.markActive(id);
        } else {
            server.execute(() -> activity.markActive(id));
        }
    }

    private void emitIfEligible(ServerPlayer player, GameplayEvent event) {
        BetterLevelingRuntime rt = runtime.get();
        if (rt != null && eligible(player)) {
            rt.dispatch(event);
        }
    }

    /** A connected, non-fake player; null otherwise. */
    private static ServerPlayer realPlayer(Entity entity) {
        if (!(entity instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return null;
        }
        MinecraftServer server = player.getServer();
        return server != null && server.getPlayerList().getPlayer(player.getUUID()) == player ? player : null;
    }

    static boolean eligible(ServerPlayer player) {
        return player.gameMode.getGameModeForPlayer().isSurvival();
    }

    private static boolean threwItself(ServerPlayer player, Entity owner) {
        return owner != null && owner.getUUID().equals(player.getUUID());
    }

    private static boolean spawnerSpawned(LivingEntity victim) {
        return victim instanceof Mob mob && MobSpawnType.isSpawner(mob.getSpawnType());
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().location().toString();
    }
}
