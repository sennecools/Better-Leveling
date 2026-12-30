package com.betterleveling.presentation;

import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatCosmeticsTest {

    @BeforeAll
    static void startRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void tintKeepsThePlainTextAndColoursThatWereSet() {
        Component message = Component.literal("go ")
                .append(Component.literal("link").withStyle(style -> style.withColor(TextColor.fromRgb(0x123456))))
                .append(" now");
        Component tinted = ChatCosmetics.tint(message, List.of(0xFF0000, 0x0000FF));
        assertEquals("go link now", tinted.getString());
        List<Component> parts = tinted.getSiblings();
        assertEquals(0xFF0000, parts.getFirst().getStyle().getColor().getValue());
        assertEquals(0x123456, parts.get(3).getStyle().getColor().getValue());
        assertEquals(0x0000FF, parts.getLast().getStyle().getColor().getValue());
        assertEquals("go link now", ChatCosmetics.tint(message, List.of(0xFF0000)).getString());
    }

    @Test
    void plateMarkerIsInvisibleAndReachesTheClient() {
        MutableComponent name = Component.empty()
                .append(ChatCosmetics.plateMarker(List.of(0x5A2FB0, 0xB48CFF), "Alex"))
                .append("Alex");
        assertEquals("Alex", name.getString());
        Component sent = ComponentSerialization.CODEC.parse(JsonOps.INSTANCE,
                ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, name).getOrThrow()).getOrThrow();
        assertEquals("betterleveling:plate:5a2fb0:b48cff:Alex",
                sent.getSiblings().getFirst().getStyle().getInsertion());
    }
}
