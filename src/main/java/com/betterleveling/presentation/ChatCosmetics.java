package com.betterleveling.presentation;

import com.betterleveling.bridge.TextGradients;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

final class ChatCosmetics {

    private ChatCosmetics() {
    }

    /** The plain text stays the same and text that already has a colour keeps it. */
    static Component tint(Component message, List<Integer> colors) {
        if (colors.size() == 1) {
            return Component.empty()
                    .withStyle(style -> style.withColor(TextColor.fromRgb(colors.getFirst())))
                    .append(message);
        }
        int length = (int) message.getString().codePoints().count();
        MutableComponent out = Component.empty();
        int[] index = {0};
        message.visit((style, text) -> {
            text.codePoints().forEach(codePoint -> {
                int rgb = TextGradients.interpolate(colors, index[0]++, length);
                out.append(Component.literal(Character.toString(codePoint))
                        .setStyle(style.getColor() != null ? style : style.withColor(TextColor.fromRgb(rgb))));
            });
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** Shows nothing in vanilla; Better-UI draws a plate behind this player's name when it finds it. */
    static Component plateMarker(List<Integer> fillAndBorder, String profileName) {
        String insertion = String.format(Locale.ROOT, "betterleveling:plate:%06x:%06x:%s",
                fillAndBorder.getFirst(), fillAndBorder.getLast(), profileName);
        return Component.literal("").setStyle(Style.EMPTY.withInsertion(insertion));
    }
}
