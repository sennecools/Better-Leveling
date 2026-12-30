package com.betterleveling.presentation;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The vanilla level-up: a title that types itself, for players whose client draws no animation. */
final class TypedTitles {

    private static final int TICKS_PER_LETTER = 2;
    private static final int STAY_TICKS = 36;
    private static final int FADE_OUT_TICKS = 8;

    private static final class Typing {
        private final int level;
        private int ticks;

        private Typing(int level) {
            this.level = level;
        }
    }

    private final Map<UUID, Typing> typing = new HashMap<>();

    void start(ServerPlayer player, int level, Component subtitle) {
        // No fade in: every new title restarts it, which would make the typing flicker.
        player.connection.send(new ClientboundSetTitlesAnimationPacket(0, STAY_TICKS, FADE_OUT_TICKS));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        typing.put(player.getUUID(), new Typing(level));
        send(player, level, 1);
    }

    void tick(MinecraftServer server) {
        typing.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Typing title = entry.getValue();
            if (player == null) {
                return true;
            }
            if (++title.ticks % TICKS_PER_LETTER != 0) {
                return false;
            }
            int letters = title.ticks / TICKS_PER_LETTER + 1;
            send(player, title.level, letters);
            return letters >= ("Level " + title.level).length();
        });
    }

    void drop(UUID player) {
        typing.remove(player);
    }

    void clear() {
        typing.clear();
    }

    private static void send(ServerPlayer player, int level, int letters) {
        player.connection.send(new ClientboundSetTitleTextPacket(LevelAnnouncement.typed(level, letters)));
    }
}
