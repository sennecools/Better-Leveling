package com.betterleveling.runtime;

import com.betterleveling.bridge.GameIds;
import com.betterleveling.core.config.ActiveTimeXp;
import com.betterleveling.core.event.GameplayEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
//? if neoforge {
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
//?} else {
/*import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
*///?}
//? if fabric && <1.21.2 {
/*import net.minecraft.world.InteractionResultHolder;
*///?}
//? if neoforge && >=1.21.2 {
/*import net.minecraft.world.entity.EntitySpawnReason;
*///?} else if neoforge {
import net.minecraft.world.entity.MobSpawnType;
//?}

import java.util.UUID;
import java.util.function.Supplier;

/** §13.4: turns loader game events into GameplayEvents on the main thread, with anti-AFK and anti-farm checks. */
final class GameplayRouter {

    private static final int TICKS_PER_SECOND = 20;

    private final Supplier<BetterLevelingRuntime> runtime;
    private final ActivityTracker activity = new ActivityTracker();
    private final PlacedBlockTracker placed =
            new PlacedBlockTracker(PlacedBlockTracker.DEFAULT_CAPACITY_PER_DIMENSION);
    //? if fabric {
    /*private final FabricStatWatch stats = new FabricStatWatch(this::onCraftedStat, this::onPickedUpStat);
    private final FabricSpawnerMarks spawnerMarks = new FabricSpawnerMarks();
    private Runnable pendingPlacement;
    *///?}

    GameplayRouter(Supplier<BetterLevelingRuntime> runtime) {
        this.runtime = runtime;
    }

    //? if neoforge {
    void register(IEventBus bus) {
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> onLogin(e.getEntity()));
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> onLogout(e.getEntity()));
        bus.addListener(ServerTickEvent.Post.class, e -> onServerTick(e.getServer()));
        bus.addListener(PlayerEvent.ItemCraftedEvent.class, this::onCrafted);
        bus.addListener(ItemEntityPickupEvent.Post.class, this::onPickup);
        bus.addListener(EventPriority.LOWEST, false, BlockEvent.BreakEvent.class,
                e -> onBreak(e.getLevel(), e.getPos(), e.getState(), e.getPlayer()));
        bus.addListener(EventPriority.LOWEST, false, BlockEvent.EntityPlaceEvent.class, this::onPlace);
        bus.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class,
                e -> onDeath(e.getEntity(), e.getSource()));
        bus.addListener(ServerChatEvent.class, e -> markActive(e.getPlayer()));
        bus.addListener(AttackEntityEvent.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.LeftClickBlock.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.EntityInteract.class, e -> markActive(e.getEntity()));
        bus.addListener(PlayerInteractEvent.EntityInteractSpecific.class, e -> markActive(e.getEntity()));
    }
    //?} else {
    /*void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onLogin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> onLogout(handler.getPlayer())));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> spawnerMarks.clear());
        ServerTickEvents.END_SERVER_TICK.register(this::onServerTick);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel) {
                finishPlacement();
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register(
                (level, player, pos, state, blockEntity) -> onBreak(level, pos, state, player));
        UseBlockCallback.EVENT.register(this::onUseBlock);
        ServerLivingEntityEvents.AFTER_DEATH.register(this::onDeath);
        ServerEntityEvents.ENTITY_LOAD.register(this::onEntityLoad);
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> spawnerMarks.entityUnloaded(entity));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register(spawnerMarks::blockEntityLoaded);
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(spawnerMarks::blockEntityUnloaded);
        ServerWorldEvents.UNLOAD.register((server, level) -> spawnerMarks.levelUnloaded(level));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register(
                (player, origin, destination) -> stats.trackThrownNear(player));
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> markActive(sender));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> passActive(player));
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> passActive(player));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> passActive(player));
        UseItemCallback.EVENT.register(this::onUseItem);
    }
    *///?}

    /** Transient state never outlives a server run. */
    void reset() {
        activity.clear();
        placed.clear();
        //? if fabric {
        /*stats.clear();
        pendingPlacement = null;
        *///?}
    }

    private void onLogin(Entity entity) {
        BetterLevelingRuntime rt = runtime.get();
        if (rt == null || !(entity instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        //? if fabric {
        /*stats.start(player);
        *///?}
        rt.dispatch(new GameplayEvent.PlayerJoined(player.getUUID(), profileName(player)));
    }

    private void onLogout(Entity entity) {
        if (!(entity instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        activity.remove(player.getUUID());
        //? if fabric {
        /*stats.stop(player.getUUID());
        *///?}
        BetterLevelingRuntime rt = runtime.get();
        if (rt != null) {
            rt.dispatch(new GameplayEvent.PlayerLeft(player.getUUID()));
        }
    }

    private void onServerTick(MinecraftServer server) {
        //? if fabric {
        /*finishPlacement();
        *///?}
        BetterLevelingRuntime rt = runtime.get();
        if (rt == null) {
            return;
        }
        rt.tick();
        int tick = server.getTickCount();
        //? if fabric {
        /*for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player instanceof FakePlayer)) {
                stats.tick(player, tick);
            }
        }
        *///?}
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

    //? if neoforge {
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

    private static boolean threwItself(ServerPlayer player, Entity owner) {
        return owner != null && owner.getUUID().equals(player.getUUID());
    }
    //?} else {
    /*private void onCraftedStat(ServerPlayer player, Item item, int count) {
        activity.markActive(player.getUUID());
        emitIfEligible(player, new GameplayEvent.ItemCrafted(player.getUUID(), GameIds.item(item), count));
    }

    private void onPickedUpStat(ServerPlayer player, Item item, int count) {
        emitIfEligible(player, new GameplayEvent.ItemObtained(player.getUUID(), GameIds.item(item), count));
    }

    // Resolve the previous use before another use or break can change the observed blocks.
    private void finishPlacement() {
        Runnable pending = pendingPlacement;
        pendingPlacement = null;
        if (pending != null && runtime.get() != null) {
            pending.run();
        }
    }

    private InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        markActive(player);
        if (level instanceof ServerLevel serverLevel && runtime.get() != null) {
            finishPlacement();
            FabricPlacementProbe probe = FabricPlacementProbe.capture(serverLevel, hit);
            String dimension = dimension(serverLevel);
            pendingPlacement = () -> probe.forEachPlaced(pos -> placed.record(dimension, pos));
        }
        return InteractionResult.PASS;
    }

    // Spawner marks hold no world data, so they track from startup on; spawn chunks load before the runtime starts.
    private void onEntityLoad(Entity entity, ServerLevel level) {
        spawnerMarks.entityLoaded(entity, level);
        if (entity instanceof ItemEntity item && runtime.get() != null) {
            stats.trackThrown(item);
        }
    }

    private InteractionResult passActive(Player player) {
        markActive(player);
        return InteractionResult.PASS;
    }
    *///?}
    //? if fabric && >=1.21.2 {
    /*private InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
        markActive(player);
        return InteractionResult.PASS;
    }

    *///?} else if fabric {
    /*private InteractionResultHolder<ItemStack> onUseItem(Player player, Level level, InteractionHand hand) {
        markActive(player);
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    *///?}

    private void onBreak(LevelAccessor accessor, BlockPos pos, BlockState state, Entity breaker) {
        if (!(accessor instanceof ServerLevel level)) {
            return;
        }
        boolean wasPlaced = placed.consume(dimension(level), pos.asLong());
        ServerPlayer player = realPlayer(breaker);
        if (player == null) {
            return;
        }
        activity.markActive(player.getUUID());
        if (!wasPlaced && !state.isAir()) {
            emitIfEligible(player, new GameplayEvent.BlockMined(player.getUUID(), GameIds.block(state)));
        }
    }

    private void onDeath(LivingEntity victim, DamageSource source) {
        if (victim instanceof Player || victim.level().isClientSide()) {
            return;
        }
        ServerPlayer killer = realPlayer(source.getEntity());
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
        MinecraftServer server = player.level().getServer();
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
        MinecraftServer server = player.level().getServer();
        return server != null && server.getPlayerList().getPlayer(player.getUUID()) == player ? player : null;
    }

    static boolean eligible(ServerPlayer player) {
        return player.gameMode.getGameModeForPlayer().isSurvival();
    }

    private boolean spawnerSpawned(LivingEntity victim) {
        //? if fabric {
        /*return spawnerMarks.marked(victim);
        *///?} else if neoforge && >=1.21.2 {
        /*return victim instanceof Mob mob && EntitySpawnReason.isSpawner(mob.getSpawnType());
        *///?} else {
        return victim instanceof Mob mob && MobSpawnType.isSpawner(mob.getSpawnType());
        //?}
    }

    private static String profileName(ServerPlayer player) {
        //? if >=1.21.9 {
        /*return player.getGameProfile().name();*/
        //?} else {
        return player.getGameProfile().getName();
        //?}
    }

    private static String dimension(ServerLevel level) {
        //? if >=1.21.11 {
        /*return level.dimension().identifier().toString();*/
        //?} else {
        return level.dimension().location().toString();
        //?}
    }
}
