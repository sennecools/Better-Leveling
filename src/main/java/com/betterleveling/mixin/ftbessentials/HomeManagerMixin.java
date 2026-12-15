package com.betterleveling.mixin.ftbessentials;

import com.betterleveling.integration.perks.HomeLimitHook;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the level home bonus to FTB Essentials' max homes; gated by BetterLevelingMixinPlugin. */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbessentials.util.SavedTeleportManager$HomeManager", remap = false)
public abstract class HomeManagerMixin {

    // Name-only: on production Fabric the descriptor is intermediary; the plugin requires exactly one getMaxSize.
    @Inject(method = "getMaxSize", at = @At("RETURN"),
            cancellable = true, require = 0, remap = false)
    private void betterleveling$addLevelHomes(ServerPlayer player, CallbackInfoReturnable<Integer> cir) {
        int bonus = player == null ? 0 : HomeLimitHook.bonus(player.getUUID());
        if (bonus > 0) {
            cir.setReturnValue((int) Math.min(Integer.MAX_VALUE, (long) cir.getReturnValueI() + bonus));
        }
    }
}
