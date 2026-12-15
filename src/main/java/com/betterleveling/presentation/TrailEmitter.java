package com.betterleveling.presentation;

import com.betterleveling.core.config.PresentationConfig;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.service.RuleSet;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.21.11 {
/*import net.minecraft.resources.Identifier;
*///?} else {
import net.minecraft.resources.ResourceLocation;
//?}
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

final class TrailEmitter {

    private static final Logger LOG = LoggerFactory.getLogger(TrailEmitter.class);
    private static final double VANILLA_PARTICLE_RANGE = 32;

    private final MinecraftServer server;
    private final Function<UUID, Loadout> loadouts;
    private final TrailRotation rotation = new TrailRotation();
    private final Set<String> rejectedParticles = new HashSet<>();

    TrailEmitter(MinecraftServer server, Function<UUID, Loadout> loadouts) {
        this.server = server;
        this.loadouts = loadouts;
    }

    void set(UUID player, Loadout loadout) {
        rotation.set(player, loadout.equipped(CosmeticCategory.TRAIL).isPresent());
    }

    void remove(UUID player) {
        rotation.remove(player);
    }

    void clear() {
        rotation.clear();
    }

    void tick(long tick, RuleSet rules) {
        PresentationConfig config = rules.config().presentation();
        if (!config.trails() || tick % config.trailIntervalTicks() != 0) {
            return;
        }
        for (UUID id : rotation.next(config.trailMaxPlayersPerTick())) {
            ServerPlayer owner = server.getPlayerList().getPlayer(id);
            if (owner == null || !owner.isAlive() || Visibility.concealed(server, owner)) {
                continue;
            }
            NameDecor.equipped(loadouts.apply(id), rules.cosmetics(), CosmeticCategory.TRAIL)
                    .flatMap(this::particle)
                    .ifPresent(particle -> puff(owner, particle, config.trailViewDistance()));
        }
    }

    private void puff(ServerPlayer owner, SimpleParticleType particle, int viewDistance) {
        ServerLevel level = (ServerLevel) owner.level();
        double x = owner.getX();
        double y = owner.getY() + 0.2;
        double z = owner.getZ();
        //? if >=1.21.11 {
        /*String dimension = level.dimension().identifier().toString();
        *///?} else {
        String dimension = level.dimension().location().toString();
        //?}
        if (!rotation.puff(owner.getUUID(), dimension, x, y, z)) {
            return;
        }
        double maxSquared = (double) viewDistance * viewDistance;
        boolean longRange = viewDistance > VANILLA_PARTICLE_RANGE;
        for (ServerPlayer viewer : level.players()) {
            boolean wants = viewer == owner
                    || loadouts.apply(viewer.getUUID()).enabled(CosmeticToggle.SEE_OTHER_TRAILS);
            if (wants && viewer.distanceToSqr(owner) <= maxSquared) {
                //? if >=1.21.4 {
                /*level.sendParticles(viewer, particle, longRange, false, x, y, z, 2, 0.2, 0.1, 0.2, 0.01);
                *///?} else {
                level.sendParticles(viewer, particle, longRange, x, y, z, 2, 0.2, 0.1, 0.2, 0.01);
                //?}
            }
        }
    }

    private Optional<SimpleParticleType> particle(CosmeticDefinition def) {
        //? if >=1.21.11 {
        /*Identifier id = Identifier.parse(def.resourceId());
        *///?} else {
        ResourceLocation id = ResourceLocation.parse(def.resourceId());
        //?}
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElse(null);
        if (type instanceof SimpleParticleType simple) {
            return Optional.of(simple);
        }
        if (rejectedParticles.add(def.resourceId())) {
            LOG.warn("Cosmetic {}: {} is not a simple particle type; no trail shown", def.id(), def.resourceId());
        }
        return Optional.empty();
    }
}
