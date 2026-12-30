package com.betterleveling.presentation;

import com.betterleveling.bridge.TextGradients;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Comparator;
import java.util.List;

/** What a level-up says: the data for Better-UI, the chat line and the parts of the vanilla title. */
final class LevelAnnouncement {

    static final int GOLD = 0xFFC23D;
    private static final int GREY = 0xAAAAAA;
    private static final int WHITE = 0xFFFFFF;
    private static final int TYPING = 0xFFE08A;
    private static final List<Integer> NUMBER_COLORS = List.of(0xFFF3C4, GOLD);
    private static final List<Integer> PLAIN_UNLOCK_COLORS = List.of(0xA9B9E6, 0x7F97FF);
    private static final int MAX_UNLOCKS = 8;

    private LevelAnnouncement() {
    }

    /** Titles first, then badges, then the rest, so the one line shows what matters most. */
    static List<CosmeticDefinition> ordered(List<CosmeticDefinition> unlocks) {
        return unlocks.stream()
                .sorted(Comparator.comparingInt(unlock -> switch (unlock.category()) {
                    case TITLE -> 0;
                    case BADGE -> 1;
                    default -> 2;
                }))
                .toList();
    }

    static String json(int oldLevel, int level, List<CosmeticDefinition> unlocks) {
        JsonArray list = new JsonArray();
        ordered(unlocks).stream().limit(MAX_UNLOCKS).forEach(unlock -> {
            JsonArray colors = new JsonArray();
            unlock.colors().forEach(colors::add);
            JsonObject entry = new JsonObject();
            entry.addProperty("label", label(unlock.category()));
            entry.addProperty("name", unlock.displayName());
            entry.add("colors", colors);
            list.add(entry);
        });
        JsonObject data = new JsonObject();
        data.addProperty("level", level);
        data.addProperty("oldLevel", oldLevel);
        data.add("unlocks", list);
        return data.toString();
    }

    static Component chatLine(String name, int level) {
        return Component.empty()
                .append(TextGradients.colored(name, WHITE))
                .append(TextGradients.colored(" reached ", GREY))
                .append(TextGradients.colored("Level " + level, GOLD).withStyle(style -> style.withBold(true)));
    }

    /** The first letters of "Level N", in one colour while it is typed and as a gradient once it is complete. */
    static Component typed(int level, int letters) {
        String full = "Level " + level;
        if (letters < full.length()) {
            return TextGradients.colored(full.substring(0, letters), TYPING);
        }
        return TextGradients.gradient(full, NUMBER_COLORS);
    }

    static Component subtitle(List<CosmeticDefinition> unlocks) {
        if (unlocks.isEmpty()) {
            return TextGradients.colored("LEVEL UP", GOLD);
        }
        CosmeticDefinition first = ordered(unlocks).get(0);
        MutableComponent line = Component.empty()
                .append(TextGradients.colored(label(first.category()) + " unlocked: ", WHITE))
                .append(TextGradients.gradient(first.displayName(),
                        first.colors().isEmpty() ? PLAIN_UNLOCK_COLORS : first.colors()));
        if (unlocks.size() > 1) {
            line.append(TextGradients.colored(" +" + (unlocks.size() - 1) + " more", WHITE));
        }
        return line;
    }

    private static String label(CosmeticCategory category) {
        return switch (category) {
            case TITLE -> "Title";
            case BADGE -> "Badge";
            case NAME_GRADIENT -> "Name color";
            case TRAIL -> "Trail";
            case JOIN_MESSAGE -> "Join message";
            case LEAVE_MESSAGE -> "Leave message";
            case DEATH_MESSAGE -> "Death message";
            case LEVEL_UP_EFFECT -> "Level effect";
            case CHAT_COLOR -> "Chat color";
            case NAME_PLATE -> "Name plate";
        };
    }
}
