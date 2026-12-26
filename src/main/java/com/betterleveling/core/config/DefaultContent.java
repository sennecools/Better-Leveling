package com.betterleveling.core.config;

import com.betterleveling.core.cosmetic.CosmeticDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Built-in default content written to a fresh config file. */
final class DefaultContent {

    private DefaultContent() {
    }

    static List<StarTier> starTiers() {
        String[] icons = {"✧", "✦", "★", "✯", "✪", "✫", "✬", "✭", "✮", "✰", "❂"};
        int[] colors = {0xAAAAAA, 0xFFFFFF, 0xFFFF55, 0xFFAA00, 0x55FFFF, 0x55FF55, 0xFF55FF, 0xFF5555, 0x00AAAA,
                0x5555FF, 0xFFD700};
        List<StarTier> tiers = new ArrayList<>();
        for (int i = 0; i < icons.length; i++) {
            tiers.add(new StarTier(i, icons[i], colors[i]));
        }
        return tiers;
    }

    static List<LevelMilestone> milestones() {
        Map<Integer, List<String>> cosmetics = Map.ofEntries(
                Map.entry(5, List.of("title_novice")),
                Map.entry(10, List.of("title_adventurer", "effect_classic")),
                Map.entry(15, List.of("badge_spark")),
                Map.entry(20, List.of("gradient_sunset")),
                Map.entry(25, List.of("title_veteran")),
                Map.entry(30, List.of("trail_happy")),
                Map.entry(35, List.of("badge_moon")),
                Map.entry(40, List.of("gradient_ocean", "join_herald")),
                Map.entry(45, List.of("leave_credits")),
                Map.entry(50, List.of("title_champion", "trail_flame")),
                Map.entry(55, List.of("death_plot_twist")),
                Map.entry(60, List.of("badge_crown")),
                Map.entry(65, List.of("title_unbroken")),
                Map.entry(70, List.of("gradient_aurora")),
                Map.entry(75, List.of("title_legend")),
                Map.entry(80, List.of("trail_end_rod")),
                Map.entry(85, List.of("join_boss_music")),
                Map.entry(90, List.of("gradient_royal")),
                Map.entry(95, List.of("trail_totem")),
                Map.entry(100, List.of("title_mythic", "badge_mythic", "effect_mythic")));
        List<LevelMilestone> milestones = new ArrayList<>();
        for (int level = 5; level <= 100; level += 5) {
            int claims = level % 10 == 0 ? 2 : 0;
            int forceLoads = level % 20 == 0 ? 1 : 0;
            int homes = level % 25 == 0 ? 1 : 0;
            milestones.add(new LevelMilestone(level, level * 1_000L, cosmetics.getOrDefault(level, List.of()),
                    claims, forceLoads, homes));
        }
        return milestones;
    }

    static Map<String, Long> miningXp() {
        Map<String, Long> xp = new LinkedHashMap<>();
        ore(xp, "coal_ore", 1);
        ore(xp, "copper_ore", 1);
        ore(xp, "iron_ore", 2);
        ore(xp, "gold_ore", 3);
        ore(xp, "redstone_ore", 2);
        ore(xp, "lapis_ore", 3);
        ore(xp, "diamond_ore", 8);
        ore(xp, "emerald_ore", 10);
        xp.put("minecraft:nether_quartz_ore", 1L);
        xp.put("minecraft:nether_gold_ore", 1L);
        xp.put("minecraft:ancient_debris", 15L);
        return xp;
    }

    private static void ore(Map<String, Long> xp, String name, long value) {
        xp.put("minecraft:" + name, value);
        xp.put("minecraft:deepslate_" + name, value);
    }

    static Map<String, Long> combatXp() {
        Map<String, Long> xp = new LinkedHashMap<>();
        xp.put("minecraft:enderman", 4L);
        xp.put("minecraft:blaze", 4L);
        xp.put("minecraft:wither_skeleton", 5L);
        xp.put("minecraft:evoker", 10L);
        xp.put("minecraft:ravager", 10L);
        xp.put("minecraft:elder_guardian", 20L);
        xp.put("minecraft:warden", 20L);
        xp.put("minecraft:wither", 20L);
        xp.put("minecraft:ender_dragon", 20L);
        return xp;
    }

    static List<ChallengeTemplate> templates() {
        return DefaultChallenges.templates();
    }

    static List<CosmeticDefinition> catalog() {
        return DefaultCosmetics.catalog();
    }
}
