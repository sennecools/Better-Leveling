package com.betterleveling.core.config;

import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.daily.ChallengeType;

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
                Map.entry(40, List.of("gradient_ocean", "join_herald")),
                Map.entry(50, List.of("title_champion", "trail_flame")),
                Map.entry(60, List.of("badge_crown")),
                Map.entry(70, List.of("gradient_aurora")),
                Map.entry(75, List.of("title_legend")),
                Map.entry(80, List.of("trail_end_rod")),
                Map.entry(90, List.of("gradient_royal")),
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
        return List.of(
                t("craft_bread", ChallengeType.CRAFT_ITEM, "minecraft:bread", 16, 10, "Craft 16 Bread"),
                t("craft_torch", ChallengeType.CRAFT_ITEM, "minecraft:torch", 64, 8, "Craft 64 Torches"),
                t("craft_any", ChallengeType.CRAFT_ITEM, "*", 64, 6, "Craft 64 items"),
                t("obtain_raw_iron", ChallengeType.OBTAIN_ITEM, "minecraft:raw_iron", 16, 8, "Collect 16 Raw Iron"),
                t("obtain_wheat", ChallengeType.OBTAIN_ITEM, "minecraft:wheat", 32, 6, "Collect 32 Wheat"),
                t("obtain_coal", ChallengeType.OBTAIN_ITEM, "minecraft:coal", 24, 6, "Collect 24 Coal"),
                t("mine_any", ChallengeType.MINE_BLOCK, "*", 256, 10, "Mine 256 blocks"),
                t("mine_stone", ChallengeType.MINE_BLOCK, "minecraft:stone", 128, 6, "Mine 128 Stone"),
                t("mine_coal_ore", ChallengeType.MINE_BLOCK, "minecraft:coal_ore", 12, 5, "Mine 12 Coal Ore"),
                t("kill_any", ChallengeType.KILL_MOB, "*", 25, 10, "Defeat 25 mobs"),
                t("kill_zombie", ChallengeType.KILL_MOB, "minecraft:zombie", 15, 6, "Defeat 15 Zombies"),
                t("kill_skeleton", ChallengeType.KILL_MOB, "minecraft:skeleton", 15, 6, "Defeat 15 Skeletons"),
                t("kill_creeper", ChallengeType.KILL_MOB, "minecraft:creeper", 8, 4, "Defeat 8 Creepers"),
                t("active_30", ChallengeType.ACTIVE_TIME, "*", 30, 8, "Play actively for 30 minutes"),
                t("catch_any", ChallengeType.CATCH_POKEMON, "*", 5, 10, "Catch 5 Pokémon"),
                t("catch_water", ChallengeType.CATCH_TYPE, "water", 3, 5, "Catch 3 Water-type Pokémon"),
                t("catch_fire", ChallengeType.CATCH_TYPE, "fire", 3, 5, "Catch 3 Fire-type Pokémon"),
                t("catch_grass", ChallengeType.CATCH_TYPE, "grass", 3, 5, "Catch 3 Grass-type Pokémon"),
                t("defeat_wild", ChallengeType.DEFEAT_WILD, "*", 10, 8, "Defeat 10 wild Pokémon"),
                t("defeat_npc", ChallengeType.DEFEAT_NPC, "*", 2, 4, "Win 2 trainer battles"),
                t("evolve_any", ChallengeType.EVOLVE_POKEMON, "*", 1, 4, "Evolve a Pokémon"),
                t("hatch_any", ChallengeType.HATCH_EGG, "*", 1, 3, "Hatch a Pokémon egg"));
    }

    private static ChallengeTemplate t(String id, ChallengeType type, String target, int amount, int weight,
                                       String description) {
        return new ChallengeTemplate(id, type, target, amount, weight, description);
    }

    static List<CosmeticDefinition> catalog() {
        return List.of(
                c("title_novice", CosmeticCategory.TITLE, "Novice", 0, 1, "Novice", List.of(0xAAAAAA), ""),
                c("title_adventurer", CosmeticCategory.TITLE, "Adventurer", 0, 1, "Adventurer", List.of(0x55FF55), ""),
                c("title_veteran", CosmeticCategory.TITLE, "Veteran", 0, 1, "Veteran", List.of(0x55FFFF), ""),
                c("title_champion", CosmeticCategory.TITLE, "Champion", 0, 1, "Champion",
                        List.of(0xFFAA00, 0xFFFF55), ""),
                c("title_legend", CosmeticCategory.TITLE, "Legend", 0, 1, "Legend", List.of(0xFF55FF, 0x5555FF), ""),
                c("title_mythic", CosmeticCategory.TITLE, "Mythic", 0, 1, "Mythic",
                        List.of(0xFF5555, 0xFFAA00, 0xFFFF55), ""),
                c("title_wanderer", CosmeticCategory.TITLE, "Wanderer", 25_000, 1, "Wanderer", List.of(0xC0C0C0), ""),
                c("title_builder", CosmeticCategory.TITLE, "Builder", 50_000, 10, "Builder", List.of(0xE0A060), ""),
                c("title_tamer", CosmeticCategory.TITLE, "Tamer", 50_000, 10, "Tamer", List.of(0x7FD17F), ""),
                c("badge_spark", CosmeticCategory.BADGE, "Spark", 0, 1, "✦", List.of(0xFFFF55), ""),
                c("badge_crown", CosmeticCategory.BADGE, "Crown", 0, 1, "♛", List.of(0xFFD700), ""),
                c("badge_mythic", CosmeticCategory.BADGE, "Mythic Sigil", 0, 1, "❂", List.of(0xFF5555), ""),
                c("badge_heart", CosmeticCategory.BADGE, "Heart", 20_000, 1, "❤", List.of(0xFF5577), ""),
                c("badge_sword", CosmeticCategory.BADGE, "Sword", 40_000, 10, "⚔", List.of(0xDDDDDD), ""),
                c("gradient_sunset", CosmeticCategory.NAME_GRADIENT, "Sunset", 0, 1, "",
                        List.of(0xFF5F6D, 0xFFC371), ""),
                c("gradient_ocean", CosmeticCategory.NAME_GRADIENT, "Ocean", 0, 1, "", List.of(0x2193B0, 0x6DD5ED), ""),
                c("gradient_aurora", CosmeticCategory.NAME_GRADIENT, "Aurora", 0, 1, "",
                        List.of(0x00C9FF, 0x92FE9D), ""),
                c("gradient_royal", CosmeticCategory.NAME_GRADIENT, "Royal", 0, 1, "", List.of(0x8E2DE2, 0x4A00E0), ""),
                c("gradient_ember", CosmeticCategory.NAME_GRADIENT, "Ember", 75_000, 15, "",
                        List.of(0xF12711, 0xF5AF19), ""),
                c("gradient_mint", CosmeticCategory.NAME_GRADIENT, "Mint", 75_000, 15, "",
                        List.of(0x00B09B, 0x96C93D), ""),
                c("trail_happy", CosmeticCategory.TRAIL, "Sparkles", 0, 1, "", List.of(), "minecraft:happy_villager"),
                c("trail_flame", CosmeticCategory.TRAIL, "Flames", 0, 1, "", List.of(), "minecraft:flame"),
                c("trail_end_rod", CosmeticCategory.TRAIL, "Starlight", 0, 1, "", List.of(), "minecraft:end_rod"),
                c("trail_heart", CosmeticCategory.TRAIL, "Hearts", 100_000, 20, "", List.of(), "minecraft:heart"),
                c("trail_cherry", CosmeticCategory.TRAIL, "Cherry Petals", 120_000, 25, "", List.of(),
                        "minecraft:cherry_leaves"),
                c("trail_soul", CosmeticCategory.TRAIL, "Soul Fire", 150_000, 35, "", List.of(),
                        "minecraft:soul_fire_flame"),
                c("join_herald", CosmeticCategory.JOIN_MESSAGE, "Herald", 0, 1, "{player} has arrived!", List.of(), ""),
                c("join_storm", CosmeticCategory.JOIN_MESSAGE, "Storm", 30_000, 5, "{player} rode in on the storm",
                        List.of(), ""),
                c("leave_wave", CosmeticCategory.LEAVE_MESSAGE, "Wave", 30_000, 5, "{player} waved goodbye",
                        List.of(), ""),
                c("death_dramatic", CosmeticCategory.DEATH_MESSAGE, "Dramatic", 40_000, 10,
                        "{player} met a dramatic end", List.of(), ""),
                c("effect_classic", CosmeticCategory.LEVEL_UP_EFFECT, "Classic", 0, 1, "", List.of(0xFFD700),
                        "minecraft:entity.player.levelup"),
                c("effect_celebration", CosmeticCategory.LEVEL_UP_EFFECT, "Celebration", 60_000, 20, "",
                        List.of(0xFF5555, 0x55FF55, 0x5555FF), "minecraft:ui.toast.challenge_complete"),
                c("effect_mythic", CosmeticCategory.LEVEL_UP_EFFECT, "Mythic", 0, 1, "",
                        List.of(0xFF5555, 0xFFAA00, 0xFFFF55), "minecraft:entity.firework_rocket.twinkle"));
    }

    private static CosmeticDefinition c(String id, CosmeticCategory category, String name, long price,
                                        int requiredLevel, String text, List<Integer> colors, String resourceId) {
        return new CosmeticDefinition(id, category, name, price, requiredLevel, text, colors, resourceId);
    }
}
