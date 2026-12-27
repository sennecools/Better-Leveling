package com.betterleveling.presentation;

import com.betterleveling.bridge.TextGradients;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
//? if >=1.21.11 {
/*import net.minecraft.resources.Identifier;
*///?} else {
import net.minecraft.resources.ResourceLocation;
//?}
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

final class LevelUpEffects {

    private static final Component TITLE = TextGradients.colored("Level Up!", 0xFFAA00);
    private static final String DEFAULT_SOUND = "minecraft:entity.player.levelup";
    private static final byte EXPLODE_FIREWORK_EVENT = 17;

    private LevelUpEffects() {
    }

    static void title(ServerPlayer player, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(TITLE));
    }

    static void sound(ServerPlayer player, Optional<CosmeticDefinition> effect) {
        String resourceId = effect.map(CosmeticDefinition::resourceId).orElse(DEFAULT_SOUND);
        //? if >=1.21.11 {
        /*Identifier id = Identifier.parse(resourceId);
        *///?} else {
        ResourceLocation id = ResourceLocation.parse(resourceId);
        //?}
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(id)
                .orElseGet(() -> SoundEvent.createVariableRangeEvent(id));
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound),
                SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F,
                player.getRandom().nextLong()));
    }

    static void firework(MinecraftServer server, ServerPlayer player, Optional<CosmeticDefinition> effect,
                         Predicate<ServerPlayer> watching) {
        List<Integer> colors = effect.map(CosmeticDefinition::colors).orElse(List.of());
        if (!colors.isEmpty() && !Visibility.concealed(server, player)) {
            burst(player, colors, watching);
        }
    }

    // Exploded by entity event and discarded at once, so it never deals firework damage.
    private static void burst(ServerPlayer player, List<Integer> colors, Predicate<ServerPlayer> watching) {
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        stack.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(
                FireworkExplosion.Shape.SMALL_BALL, new IntArrayList(colors), IntList.of(), false, true))));
        ServerLevel level = (ServerLevel) player.level();
        FireworkRocketEntity rocket =
                new FireworkRocketEntity(level, player.getX(), player.getY() + 2.5, player.getZ(), stack) {
                    @Override
                    public boolean broadcastToPlayer(ServerPlayer viewer) {
                        return super.broadcastToPlayer(viewer) && watching.test(viewer);
                    }
                };
        if (level.addFreshEntity(rocket)) {
            level.broadcastEntityEvent(rocket, EXPLODE_FIREWORK_EVENT);
            rocket.discard();
        }
    }
}
