package com.betterleveling.core.config;

import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;

import java.util.List;

/** Built-in cosmetics; per category the milestone rewards come first, then the shop by ascending price, or by level. */
final class DefaultCosmetics {

    private DefaultCosmetics() {
    }

    static List<CosmeticDefinition> catalog() {
        return List.of(
                title("title_novice", "Novice", 0, 1, 0xAAAAAA),
                title("title_adventurer", "Adventurer", 0, 1, 0x55FF55),
                title("title_veteran", "Veteran", 0, 1, 0x55FFFF),
                title("title_champion", "Champion", 0, 1, 0xFFAA00, 0xFFFF55),
                title("title_unbroken", "Unbroken", 0, 1, 0xE0EAFC, 0x7F9CF5),
                title("title_legend", "Legend", 0, 1, 0xFF55FF, 0x5555FF),
                title("title_mythic", "Mythic", 0, 1, 0xFF5555, 0xFFAA00, 0xFFFF55),
                title("title_snack", "Snack Enthusiast", 10_000, 1, 0xFFB86B),
                title("title_night_owl", "Night Owl", 15_000, 1, 0x8C9EFF),
                title("title_wanderer", "Wanderer", 25_000, 1, 0xC0C0C0),
                title("title_lost", "Probably Lost", 30_000, 5, 0xD7CCC8),
                title("title_creeper_hugger", "Creeper Hugger", 40_000, 5, 0x4CAF50, 0xB2FF59),
                title("title_builder", "Builder", 50_000, 10, 0xE0A060),
                title("title_tamer", "Tamer", 50_000, 10, 0x7FD17F),
                title("title_gravel_magnet", "Gravel Magnet", 75_000, 15, 0x9E9E9E, 0xE0E0E0),
                title("title_afk", "Professionally AFK", 120_000, 25, 0x90CAF9, 0xCE93D8),
                title("title_dragon", "Dragon Whisperer", 300_000, 40, 0xB721FF, 0xFF6EC7),
                title("title_void", "Voidwalker", 600_000, 60, 0x7F5AF0, 0x2CB67D),
                title("title_starforged", "Starforged", 1_200_000, 80, 0xFFF6B7, 0xF6416C),
                title("title_eternal", "The Eternal", 2_500_000, 95, 0xFFD700, 0xFFFFFF, 0xFFD700),

                badge("badge_spark", "Spark", 0, 1, "✦", 0xFFFF55),
                badge("badge_moon", "Crescent Moon", 0, 1, "☽", 0xC5CAE9),
                badge("badge_crown", "Crown", 0, 1, "♛", 0xFFD700),
                badge("badge_mythic", "Mythic Sigil", 0, 1, "❂", 0xFF5555),
                badge("badge_note", "Music Note", 10_000, 1, "♫", 0x69F0AE),
                badge("badge_sun", "Sun", 15_000, 1, "☀", 0xFFCA28),
                badge("badge_heart", "Heart", 20_000, 1, "❤", 0xFF5577),
                badge("badge_snowflake", "Snowflake", 30_000, 5, "❄", 0xB3E5FC),
                badge("badge_sword", "Sword", 40_000, 10, "⚔", 0xDDDDDD),
                badge("badge_pickaxe", "Pickaxe", 50_000, 10, "⛏", 0x4DD0E1),
                badge("badge_bolt", "Lightning Bolt", 90_000, 20, "⚡", 0xFFEE58),
                badge("badge_skull", "Skull", 180_000, 35, "☠", 0xECEFF1),
                badge("badge_balance", "Balance", 350_000, 50, "☯", 0xB39DDB),
                badge("badge_trident", "Trident", 900_000, 75, "🔱", 0x26C6DA),

                gradient("gradient_sunset", "Sunset", 0, 1, 0xFF5F6D, 0xFFC371),
                gradient("gradient_ocean", "Ocean", 0, 1, 0x2193B0, 0x6DD5ED),
                gradient("gradient_aurora", "Aurora", 0, 1, 0x00C9FF, 0x92FE9D),
                gradient("gradient_royal", "Royal", 0, 1, 0x8E2DE2, 0x4A00E0),
                gradient("gradient_peach", "Peach", 20_000, 1, 0xFFB199, 0xFFE0B2),
                gradient("gradient_bubblegum", "Bubblegum", 40_000, 5, 0xFF6FD8, 0xFFC3F0),
                gradient("gradient_lavender", "Lavender", 55_000, 10, 0xB993D6, 0x8CA6DB),
                gradient("gradient_ember", "Ember", 75_000, 15, 0xF12711, 0xF5AF19),
                gradient("gradient_mint", "Mint", 75_000, 15, 0x00B09B, 0x96C93D),
                gradient("gradient_frost", "Frost", 120_000, 25, 0xFFFFFF, 0x74B9FF),
                gradient("gradient_toxic", "Toxic", 200_000, 35, 0xD4FC79, 0x00E676),
                gradient("gradient_galaxy", "Galaxy", 400_000, 50, 0x5C6BC0, 0xEC407A, 0xFFB74D),
                gradient("gradient_rainbow", "Rainbow", 800_000, 70, 0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF,
                        0xFF55FF),
                gradient("gradient_midas", "Midas Touch", 2_000_000, 90, 0xFFF3B0, 0xFFD700, 0xFF8F00),

                trail("trail_happy", "Sparkles", 0, 1, "minecraft:happy_villager"),
                trail("trail_flame", "Flames", 0, 1, "minecraft:flame"),
                trail("trail_end_rod", "Starlight", 0, 1, "minecraft:end_rod"),
                trail("trail_totem", "Undying", 0, 1, "minecraft:totem_of_undying"),
                trail("trail_crit", "Critical Steps", 25_000, 1, "minecraft:crit"),
                trail("trail_snow", "Snowfall", 50_000, 10, "minecraft:snowflake"),
                trail("trail_note", "Melody", 75_000, 15, "minecraft:note"),
                trail("trail_heart", "Hearts", 100_000, 20, "minecraft:heart"),
                trail("trail_cherry", "Cherry Petals", 120_000, 25, "minecraft:cherry_leaves"),
                trail("trail_soul", "Soul Fire", 150_000, 35, "minecraft:soul_fire_flame"),
                trail("trail_witch", "Witchcraft", 220_000, 40, "minecraft:witch"),
                trail("trail_spark", "Static Charge", 350_000, 50, "minecraft:electric_spark"),
                trail("trail_enchant", "Loose Runes", 600_000, 65, "minecraft:enchant"),
                trail("trail_sculk", "Sculk Souls", 1_500_000, 85, "minecraft:sculk_soul"),

                join("join_herald", "Herald", 0, 1, "{player} has arrived!"),
                join("join_boss_music", "Boss Music", 0, 1, "The boss music starts. {player} is here."),
                join("join_snacks", "Snack Alert", 10_000, 1, "{player} is here. Hide the snacks!"),
                join("join_coffee", "Fully Caffeinated", 15_000, 1, "{player} logged in, powered by coffee"),
                join("join_wild", "Wild Encounter", 20_000, 1, "A wild {player} appeared!"),
                join("join_storm", "Storm", 30_000, 5, "{player} rode in on the storm"),
                join("join_portal", "Portal Mishap", 40_000, 5, "{player} fell out of a portal, right on time"),
                join("join_loading", "Loading Screen", 55_000, 10, "{player} finished loading. Finally!"),
                join("join_creepers", "Nervous Creepers", 75_000, 15, "{player} is here and the creepers look nervous"),
                join("join_carpet", "Red Carpet", 100_000, 20, "Roll out the red carpet, it's {player}!"),
                join("join_quest", "New Quest", 160_000, 30, "New quest unlocked: say hi to {player}"),
                join("join_prophecy", "Prophecy", 300_000, 45, "The prophecy was true. {player} has returned."),
                join("join_sky", "Build Limit", 650_000, 65, "{player} descended from the build limit"),
                join("join_cooler", "Main Character", 1_500_000, 90, "The server just got cooler. {player} is online."),

                leave("leave_credits", "Roll Credits", 0, 1, "{player} left. Roll the credits!"),
                leave("leave_bed", "Bedtime", 10_000, 1, "{player} went looking for a bed"),
                leave("leave_snack", "Snack Break", 15_000, 1, "{player} left on an important snack mission"),
                leave("leave_poof", "Poof", 20_000, 1, "{player} vanished in a puff of smoke"),
                leave("leave_wave", "Wave", 30_000, 5, "{player} waved goodbye"),
                leave("leave_pearl", "Pearl Throw", 40_000, 5, "{player} threw an ender pearl at real life"),
                leave("leave_grass", "Touch Grass", 55_000, 10, "{player} went outside to touch a grass block"),
                leave("leave_chests", "Unsorted Chests", 75_000, 15, "{player} left before sorting the chests"),
                leave("leave_sequel", "Sequel", 100_000, 20, "{player} will return in the sequel"),
                leave("leave_noclip", "Noclip", 160_000, 30, "{player} clipped through the world"),
                leave("leave_sunset", "Square Sunset", 250_000, 40, "{player} rode off into the square sunset"),
                leave("leave_stars", "Fading Stars", 450_000, 55, "The stars dim a little. Goodbye, {player}."),
                leave("leave_dragon", "Dragon Taxi", 800_000, 70, "{player} caught the last dragon home"),
                leave("leave_legend", "Living Legend", 1_500_000, 90, "{player} logged off. The legend stays online."),

                death("death_plot_twist", "Plot Twist", 0, 1, "Plot twist: {player} did not survive"),
                death("death_button", "Wrong Button", 10_000, 1, "{player} pressed the wrong button"),
                death("death_gravity", "Gravity Test", 15_000, 1, "{player} ran a safety test. It failed."),
                death("death_shortcut", "Shortcut", 25_000, 5, "{player} took the shortcut to spawn"),
                death("death_dramatic", "Dramatic", 40_000, 10, "{player} met a dramatic end"),
                death("death_lag", "Blame the Lag", 55_000, 10, "{player} would like to blame the lag"),
                death("death_loot", "Loot Drop", 75_000, 15, "{player} turned into a loot drop"),
                death("death_science", "For Science", 110_000, 20, "{player} did it for science"),
                death("death_plan", "Master Plan", 180_000, 30, "This was all part of {player}'s plan"),
                death("death_ghost", "Haunted Chunk", 300_000, 45, "{player} is now haunting this chunk"),
                death("death_speedrun", "Speedrun", 600_000, 60, "{player} set a new respawn speedrun record"),
                death("death_phoenix", "Phoenix", 1_500_000, 85, "{player} will rise from the ashes. Again."),

                effect("effect_classic", "Classic", 0, 1, "minecraft:entity.player.levelup", 0xFFD700),
                effect("effect_mythic", "Mythic", 0, 1, "minecraft:entity.firework_rocket.twinkle", 0xFF5555, 0xFFAA00,
                        0xFFFF55),
                effect("effect_chime", "Crystal Chime", 25_000, 1, "minecraft:block.amethyst_block.chime", 0xB388FF,
                        0xEA80FC),
                effect("effect_celebration", "Celebration", 60_000, 20, "minecraft:ui.toast.challenge_complete",
                        0xFF5555, 0x55FF55, 0x5555FF),
                effect("effect_goat", "Screaming Goat", 100_000, 25, "minecraft:entity.goat.screaming.ambient",
                        0xFFFFFF, 0xBCAAA4),
                effect("effect_thunder", "Thunderstrike", 250_000, 40, "minecraft:item.trident.thunder", 0x40C4FF,
                        0xFFFFFF),
                effect("effect_totem", "Second Wind", 500_000, 60, "minecraft:item.totem.use", 0x76FF03, 0xFFEA00),
                effect("effect_dragon", "Dragon's Roar", 1_500_000, 85, "minecraft:entity.ender_dragon.growl",
                        0xAA00FF, 0x212121),

                chatColor("chat_sky", "Sky Text", 20, 0x9BD8FF),
                chatColor("chat_mint", "Mint Text", 30, 0xA8F0C0),
                chatColor("chat_peach", "Peach Text", 45, 0xFFB08A, 0xFFE08A),
                chatColor("chat_blossom", "Blossom Text", 60, 0xFF9EC4, 0xD5B3FF),
                chatColor("chat_aurora", "Aurora Text", 80, 0x7DF9FF, 0xB8FF8A),

                plate("plate_amethyst", "Amethyst Plate", 40, 0x5A2FB0, 0xB48CFF),
                plate("plate_ocean", "Ocean Plate", 50, 0x1F5F8B, 0x6DD5ED),
                plate("plate_ember", "Ember Plate", 65, 0x8A3B14, 0xFFA64D),
                plate("plate_emerald", "Emerald Plate", 80, 0x1E6B45, 0x5CF2A5),
                plate("plate_royal", "Royal Plate", 95, 0x2A2438, 0xFFD700));
    }

    private static CosmeticDefinition title(String id, String title, long price, int requiredLevel,
                                            Integer... colors) {
        return new CosmeticDefinition(id, CosmeticCategory.TITLE, title, price, requiredLevel, title,
                List.of(colors), "");
    }

    private static CosmeticDefinition badge(String id, String name, long price, int requiredLevel, String glyph,
                                            int color) {
        return new CosmeticDefinition(id, CosmeticCategory.BADGE, name, price, requiredLevel, glyph,
                List.of(color), "");
    }

    private static CosmeticDefinition gradient(String id, String name, long price, int requiredLevel,
                                               Integer... stops) {
        return new CosmeticDefinition(id, CosmeticCategory.NAME_GRADIENT, name, price, requiredLevel, "",
                List.of(stops), "");
    }

    private static CosmeticDefinition chatColor(String id, String name, int requiredLevel, Integer... colors) {
        return new CosmeticDefinition(id, CosmeticCategory.CHAT_COLOR, name, 0, requiredLevel, "",
                List.of(colors), "");
    }

    private static CosmeticDefinition plate(String id, String name, int requiredLevel, int fill, int border) {
        return new CosmeticDefinition(id, CosmeticCategory.NAME_PLATE, name, 0, requiredLevel, "",
                List.of(fill, border), "");
    }

    private static CosmeticDefinition trail(String id, String name, long price, int requiredLevel, String particle) {
        return new CosmeticDefinition(id, CosmeticCategory.TRAIL, name, price, requiredLevel, "", List.of(), particle);
    }

    private static CosmeticDefinition join(String id, String name, long price, int requiredLevel, String message) {
        return message(CosmeticCategory.JOIN_MESSAGE, id, name, price, requiredLevel, message);
    }

    private static CosmeticDefinition leave(String id, String name, long price, int requiredLevel, String message) {
        return message(CosmeticCategory.LEAVE_MESSAGE, id, name, price, requiredLevel, message);
    }

    private static CosmeticDefinition death(String id, String name, long price, int requiredLevel, String message) {
        return message(CosmeticCategory.DEATH_MESSAGE, id, name, price, requiredLevel, message);
    }

    private static CosmeticDefinition message(CosmeticCategory category, String id, String name, long price,
                                              int requiredLevel, String message) {
        return new CosmeticDefinition(id, category, name, price, requiredLevel, message, List.of(), "");
    }

    private static CosmeticDefinition effect(String id, String name, long price, int requiredLevel, String sound,
                                             Integer... fireworkColors) {
        return new CosmeticDefinition(id, CosmeticCategory.LEVEL_UP_EFFECT, name, price, requiredLevel, "",
                List.of(fireworkColors), sound);
    }
}
