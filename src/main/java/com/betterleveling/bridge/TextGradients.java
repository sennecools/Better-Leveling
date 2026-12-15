package com.betterleveling.bridge;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;

import java.util.List;

/** Shared RGB text rendering for presentation and UI. */
public final class TextGradients {

    private TextGradients() {
    }

    /** Linear interpolation across stops for position index of length; one stop is a solid color. */
    public static int interpolate(List<Integer> stops, int index, int length) {
        if (stops.isEmpty()) {
            throw new IllegalArgumentException("stops must not be empty");
        }
        if (stops.size() == 1 || length <= 1) {
            return stops.get(0);
        }
        double t = (double) Math.max(0, Math.min(index, length - 1)) / (length - 1);
        double scaled = t * (stops.size() - 1);
        int lower = Math.min((int) Math.floor(scaled), stops.size() - 2);
        double local = scaled - lower;
        int a = stops.get(lower);
        int b = stops.get(lower + 1);
        int r = channel(a >> 16, b >> 16, local);
        int g = channel(a >> 8, b >> 8, local);
        int bl = channel(a, b, local);
        return (r << 16) | (g << 8) | bl;
    }

    /** Colors per code point; empty stops return plain text. */
    public static MutableComponent gradient(String text, List<Integer> stops) {
        if (stops.isEmpty()) {
            return Component.literal(text);
        }
        int[] codePoints = text.codePoints().toArray();
        MutableComponent out = Component.empty();
        for (int i = 0; i < codePoints.length; i++) {
            out.append(colored(new String(codePoints, i, 1), interpolate(stops, i, codePoints.length)));
        }
        return out;
    }

    public static MutableComponent colored(String text, int rgb) {
        return Component.literal(text).withStyle(style -> style.withColor(TextColor.fromRgb(rgb)));
    }

    private static int channel(int a, int b, double t) {
        int x = a & 0xFF;
        int y = b & 0xFF;
        return (int) Math.round(x + (y - x) * t);
    }
}
