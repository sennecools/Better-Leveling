package com.betterleveling.integration.perks;

import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.ChunkPerkPort;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** FTB Chunks personal extraClaimChunks / extraForceLoadChunks by reflection; CONTRACTS.md section 10. */
public final class FtbChunksPerkPort implements ChunkPerkPort {

    private static final Logger LOG = LoggerFactory.getLogger("betterleveling");

    private final FtbChunksAccess ftb;
    private final BooleanSupplier onMainThread;

    FtbChunksPerkPort(FtbChunksAccess ftb, BooleanSupplier onMainThread) {
        this.ftb = Objects.requireNonNull(ftb, "ftb");
        this.onMainThread = Objects.requireNonNull(onMainThread, "onMainThread");
    }

    public static Optional<FtbChunksPerkPort> create(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        ClassLoader loader = FtbChunksPerkPort.class.getClassLoader();
        try {
            FtbChunksAccess access = FtbChunksAccess.resolve(name -> Class.forName(name, false, loader));
            return Optional.of(new FtbChunksPerkPort(access, server::isSameThread));
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            LOG.warn("FTB Chunks perks disabled: unsupported FTB Chunks API ({})", e.toString());
            return Optional.empty();
        }
    }

    @Override
    public Optional<ChunkExtras> read(UUID player) {
        Objects.requireNonNull(player, "player");
        requireMainThread();
        try {
            Optional<Object> manager = ftb.loadedManager();
            if (manager.isEmpty()) {
                return Optional.empty();
            }
            Optional<Object> data = ftb.personalData(manager.get(), player);
            if (data.isEmpty()) {
                return Optional.empty();
            }
            int claims = ftb.extraClaimChunks(data.get());
            int forceLoads = ftb.extraForceLoadChunks(data.get());
            if (claims < 0 || forceLoads < 0) {
                LOG.warn("FTB Chunks extras of {} are negative ({} claim, {} force-load); perks not synced until fixed",
                        player, claims, forceLoads);
                return Optional.empty();
            }
            return Optional.of(new ChunkExtras(claims, forceLoads));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("FTB Chunks read for {} failed", player, e);
            return Optional.empty();
        }
    }

    @Override
    public boolean write(UUID player, ChunkExtras extras) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(extras, "extras");
        requireMainThread();
        Object personal = null;
        Extras previous = null;
        Object effective;
        try {
            Optional<Object> manager = ftb.loadedManager();
            if (manager.isEmpty()) {
                return false;
            }
            Optional<Object> data = ftb.personalData(manager.get(), player);
            if (data.isEmpty()) {
                return false;
            }
            personal = data.get();
            previous = new Extras(ftb.extraClaimChunks(personal), ftb.extraForceLoadChunks(personal));
            ftb.setExtras(personal, extras.claimChunks(), extras.forceLoadChunks());
            ftb.markDirty(personal);
            effective = ftb.effectiveData(manager.get(), personal, player);
            ftb.updateLimits(personal);
            if (effective != personal) {
                ftb.updateLimits(effective);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("FTB Chunks write for {} failed", player, e);
            if (previous != null) {
                restore(player, personal, previous);
            }
            return false;
        }
        try {
            ftb.sendGeneralData(effective);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("FTB Chunks limits of {} applied but the client refresh packet failed", player, e);
        }
        return true;
    }

    private void restore(UUID player, Object personal, Extras previous) {
        try {
            ftb.setExtras(personal, previous.claims(), previous.forceLoads());
            ftb.markDirty(personal);
            ftb.updateLimits(personal);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.error("FTB Chunks extras of {} could not be restored to {}", player, previous, e);
        }
    }

    private record Extras(int claims, int forceLoads) {
    }

    private void requireMainThread() {
        if (!onMainThread.getAsBoolean()) {
            throw new IllegalStateException("FTB Chunks perks are main-thread only");
        }
    }
}
