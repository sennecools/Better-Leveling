package com.betterleveling.core.config;

import com.betterleveling.core.daily.ChallengeType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Default daily pool, aimed at about 20-30 (medium), 45-60 (hard) and 90+ (expert) minutes of focused play. */
final class DefaultChallenges {

    private static final int VETERAN = 40;

    private static final String ZOMBIES = mc("zombie", "zombie_villager", "husk", "drowned");
    private static final String SKELETONS = mc("skeleton", "stray", "bogged");
    private static final String RAIDERS = mc("pillager", "vindicator", "evoker", "ravager", "witch");
    private static final String LOGS = mc("oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log",
            "dark_oak_log", "mangrove_log", "cherry_log");
    private static final String FISH = mc("cod", "salmon", "tropical_fish", "pufferfish");
    private static final String OVERWORLD_ORES = Stream.of("coal", "copper", "iron", "gold", "redstone", "lapis",
            "diamond", "emerald").map(DefaultChallenges::ore).collect(Collectors.joining(","));
    private static final String CONCRETE_POWDER = Stream.of("white", "orange", "magenta", "light_blue", "yellow",
                    "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")
            .map(color -> mc(color + "_concrete_powder")).collect(Collectors.joining(","));

    private DefaultChallenges() {
    }

    static List<ChallengeTemplate> templates() {
        List<ChallengeTemplate> pool = new ArrayList<>();
        medium(new Tier(pool, "medium"));
        hard(new Tier(pool, "hard"));
        expert(new Tier(pool, "expert"));
        return List.copyOf(pool);
    }

    private static void medium(Tier t) {
        t.until(39, "mine_any", ChallengeType.MINE_BLOCK, "*", 768, 9, "Mine %d blocks");
        t.from(VETERAN, "mine_any_veteran", ChallengeType.MINE_BLOCK, "*", 1536, 9, "Mine %d blocks");
        t.add("mine_stone", ChallengeType.MINE_BLOCK, mc("stone"), 384, 6, "Mine %d Stone");
        t.add("mine_coal_ore", ChallengeType.MINE_BLOCK, ore("coal"), 48, 5, "Mine %d Coal Ore");
        t.add("mine_iron_ore", ChallengeType.MINE_BLOCK, ore("iron"), 40, 6, "Mine %d Iron Ore");
        t.add("mine_logs", ChallengeType.MINE_BLOCK, LOGS, 192, 6, "Chop %d logs");
        t.add("mine_sand", ChallengeType.MINE_BLOCK, mc("sand", "red_sand", "gravel"), 512, 5,
                "Dig %d Sand or Gravel");
        t.from(15, "mine_nether_rock", ChallengeType.MINE_BLOCK, mc("netherrack", "basalt", "blackstone"), 768, 4,
                "Mine %d Netherrack, Basalt or Blackstone");

        t.until(39, "kill_any", ChallengeType.KILL_MOB, "*", 50, 9, "Defeat %d hostile mobs");
        t.from(VETERAN, "kill_any_veteran", ChallengeType.KILL_MOB, "*", 80, 9, "Defeat %d hostile mobs");
        t.add("kill_zombie", ChallengeType.KILL_MOB, ZOMBIES, 25, 6, "Defeat %d Zombies, Husks or Drowned");
        t.add("kill_skeleton", ChallengeType.KILL_MOB, SKELETONS, 25, 6, "Defeat %d Skeletons, Strays or Bogged");
        t.add("kill_creeper", ChallengeType.KILL_MOB, mc("creeper"), 12, 5, "Defeat %d Creepers");
        t.add("kill_spider", ChallengeType.KILL_MOB, mc("spider", "cave_spider"), 20, 5, "Defeat %d Spiders");
        t.from(15, "kill_nether", ChallengeType.KILL_MOB, mc("zombified_piglin", "piglin", "hoglin", "magma_cube",
                "ghast", "blaze", "wither_skeleton"), 40, 4, "Defeat %d Nether monsters");

        t.until(49, "obtain_raw_iron", ChallengeType.OBTAIN_ITEM, mc("raw_iron"), 64, 6, "Collect %d Raw Iron");
        t.until(49, "obtain_coal", ChallengeType.OBTAIN_ITEM, mc("coal"), 96, 5, "Collect %d Coal");
        t.add("obtain_raw_copper", ChallengeType.OBTAIN_ITEM, mc("raw_copper"), 160, 4, "Collect %d Raw Copper");
        t.add("obtain_wheat", ChallengeType.OBTAIN_ITEM, mc("wheat"), 128, 6, "Collect %d Wheat");
        t.add("obtain_meat", ChallengeType.OBTAIN_ITEM, mc("beef", "porkchop", "mutton", "chicken", "rabbit"), 64, 5,
                "Collect %d raw meat");
        t.add("obtain_leather", ChallengeType.OBTAIN_ITEM, mc("leather"), 24, 4, "Collect %d Leather");
        t.add("obtain_fish", ChallengeType.OBTAIN_ITEM, FISH, 24, 6, "Collect %d raw fish");
        t.add("obtain_bone", ChallengeType.OBTAIN_ITEM, mc("bone"), 32, 4, "Collect %d Bones");
        t.from(15, "obtain_quartz", ChallengeType.OBTAIN_ITEM, mc("quartz"), 128, 5, "Collect %d Nether Quartz");

        t.until(49, "craft_bread", ChallengeType.CRAFT_ITEM, mc("bread"), 48, 5, "Craft %d Bread");
        t.until(39, "craft_torch", ChallengeType.CRAFT_ITEM, mc("torch"), 256, 5, "Craft %d Torches");
        t.until(39, "craft_iron_armor", ChallengeType.CRAFT_ITEM, mc("iron_helmet", "iron_chestplate",
                "iron_leggings", "iron_boots"), 12, 4, "Craft %d pieces of Iron Armor");
        t.add("craft_lantern", ChallengeType.CRAFT_ITEM, mc("lantern"), 48, 4, "Craft %d Lanterns");
        t.add("craft_arrow", ChallengeType.CRAFT_ITEM, mc("arrow"), 96, 4, "Craft %d Arrows");
        t.add("craft_cake", ChallengeType.CRAFT_ITEM, mc("cake"), 6, 4, "Craft %d Cakes");
        t.add("craft_rail", ChallengeType.CRAFT_ITEM, mc("rail"), 128, 3, "Craft %d Rails");
        t.add("craft_concrete_powder", ChallengeType.CRAFT_ITEM, CONCRETE_POWDER, 256, 4,
                "Craft %d Concrete Powder of any color");
        t.from(10, "craft_redstone_parts", ChallengeType.CRAFT_ITEM, mc("repeater", "comparator", "observer",
                "piston", "dispenser"), 48, 4, "Craft %d redstone components");

        t.add("active_45", ChallengeType.ACTIVE_TIME, "*", 45, 8, "Play actively for %d minutes");

        t.add("catch_any", ChallengeType.CATCH_POKEMON, "*", 12, 16, "Catch %d Pokémon");
        t.add("catch_water", ChallengeType.CATCH_TYPE, "water", 5, 7, "Catch %d Water-type Pokémon");
        t.add("catch_fire", ChallengeType.CATCH_TYPE, "fire", 4, 7, "Catch %d Fire-type Pokémon");
        t.add("catch_grass", ChallengeType.CATCH_TYPE, "grass", 5, 7, "Catch %d Grass-type Pokémon");
        t.add("catch_bug", ChallengeType.CATCH_TYPE, "bug", 5, 7, "Catch %d Bug-type Pokémon");
        t.add("defeat_wild", ChallengeType.DEFEAT_WILD, "*", 20, 13, "Defeat %d wild Pokémon");
        t.add("defeat_npc", ChallengeType.DEFEAT_NPC, "*", 3, 6, "Win %d trainer battles");
        t.add("evolve_any", ChallengeType.EVOLVE_POKEMON, "*", 2, 6, "Evolve %d Pokémon");
        t.add("hatch_any", ChallengeType.HATCH_EGG, "*", 1, 4, "Hatch a Pokémon egg");
    }

    private static void hard(Tier t) {
        t.until(39, "mine_any_hard", ChallengeType.MINE_BLOCK, "*", 2048, 9, "Mine %d blocks");
        t.from(VETERAN, "mine_any_hard_veteran", ChallengeType.MINE_BLOCK, "*", 3072, 9, "Mine %d blocks");
        t.add("mine_deep_rock", ChallengeType.MINE_BLOCK, mc("deepslate", "tuff"), 1024, 6,
                "Mine %d Deepslate or Tuff");
        t.add("mine_ores", ChallengeType.MINE_BLOCK, OVERWORLD_ORES, 192, 8, "Mine %d Overworld ores");
        t.add("mine_diamond_ore", ChallengeType.MINE_BLOCK, ore("diamond"), 8, 6, "Mine %d Diamond Ore");
        t.add("mine_redstone_lapis_ore", ChallengeType.MINE_BLOCK, ore("redstone") + "," + ore("lapis"), 64, 5,
                "Mine %d Redstone or Lapis Ore");
        t.add("mine_logs_hard", ChallengeType.MINE_BLOCK, LOGS, 512, 5, "Chop %d logs");
        t.from(15, "mine_obsidian", ChallengeType.MINE_BLOCK, mc("obsidian"), 32, 4, "Mine %d Obsidian");
        t.from(15, "mine_nether_ores", ChallengeType.MINE_BLOCK, mc("nether_quartz_ore", "nether_gold_ore"), 192, 5,
                "Mine %d Nether Quartz or Nether Gold Ore");

        t.until(39, "kill_any_hard", ChallengeType.KILL_MOB, "*", 120, 9, "Defeat %d hostile mobs");
        t.from(VETERAN, "kill_any_hard_veteran", ChallengeType.KILL_MOB, "*", 180, 9, "Defeat %d hostile mobs");
        t.add("kill_zombie_hard", ChallengeType.KILL_MOB, ZOMBIES, 60, 5, "Defeat %d Zombies, Husks or Drowned");
        t.add("kill_skeleton_hard", ChallengeType.KILL_MOB, SKELETONS, 60, 5,
                "Defeat %d Skeletons, Strays or Bogged");
        t.add("kill_creeper_hard", ChallengeType.KILL_MOB, mc("creeper"), 25, 5, "Defeat %d Creepers");
        t.from(15, "kill_enderman", ChallengeType.KILL_MOB, mc("enderman"), 20, 5, "Defeat %d Endermen");
        t.from(20, "kill_raiders", ChallengeType.KILL_MOB, RAIDERS, 20, 4, "Defeat %d raiders or Witches");
        t.from(25, "kill_guardian", ChallengeType.KILL_MOB, mc("guardian", "elder_guardian"), 30, 3,
                "Defeat %d Guardians");

        t.add("obtain_raw_gold", ChallengeType.OBTAIN_ITEM, mc("raw_gold"), 40, 5, "Collect %d Raw Gold");
        t.add("obtain_wheat_hard", ChallengeType.OBTAIN_ITEM, mc("wheat"), 384, 5, "Collect %d Wheat");
        t.add("obtain_fish_hard", ChallengeType.OBTAIN_ITEM, FISH, 64, 5, "Collect %d raw fish");
        t.from(10, "obtain_slime_ball", ChallengeType.OBTAIN_ITEM, mc("slime_ball"), 48, 4, "Collect %d Slimeballs");
        t.from(10, "obtain_amethyst_shard", ChallengeType.OBTAIN_ITEM, mc("amethyst_shard"), 64, 4,
                "Collect %d Amethyst Shards");
        t.from(15, "obtain_ender_pearl", ChallengeType.OBTAIN_ITEM, mc("ender_pearl"), 12, 4,
                "Collect %d Ender Pearls");
        t.from(20, "obtain_blaze_rod", ChallengeType.OBTAIN_ITEM, mc("blaze_rod"), 24, 5, "Collect %d Blaze Rods");

        t.add("craft_stone_bricks", ChallengeType.CRAFT_ITEM, mc("stone_bricks"), 512, 5, "Craft %d Stone Bricks");
        t.add("craft_anvil", ChallengeType.CRAFT_ITEM, mc("anvil"), 4, 4, "Craft %d Anvils");
        t.add("craft_hopper", ChallengeType.CRAFT_ITEM, mc("hopper"), 24, 4, "Craft %d Hoppers");
        t.from(10, "craft_powered_rail", ChallengeType.CRAFT_ITEM, mc("powered_rail"), 48, 3,
                "Craft %d Powered Rails");
        t.from(15, "craft_golden_apple", ChallengeType.CRAFT_ITEM, mc("golden_apple"), 6, 4,
                "Craft %d Golden Apples");
        t.from(15, "craft_enchanting_table", ChallengeType.CRAFT_ITEM, mc("enchanting_table"), 4, 3,
                "Craft %d Enchanting Tables");

        t.add("active_90", ChallengeType.ACTIVE_TIME, "*", 90, 7, "Play actively for %d minutes");

        t.add("catch_any_hard", ChallengeType.CATCH_POKEMON, "*", 30, 15, "Catch %d Pokémon");
        t.add("catch_electric", ChallengeType.CATCH_TYPE, "electric", 6, 7, "Catch %d Electric-type Pokémon");
        t.add("catch_ground", ChallengeType.CATCH_TYPE, "ground", 8, 7, "Catch %d Ground-type Pokémon");
        t.add("catch_psychic", ChallengeType.CATCH_TYPE, "psychic", 6, 7, "Catch %d Psychic-type Pokémon");
        t.add("defeat_wild_hard", ChallengeType.DEFEAT_WILD, "*", 50, 12, "Defeat %d wild Pokémon");
        t.add("defeat_npc_hard", ChallengeType.DEFEAT_NPC, "*", 8, 6, "Win %d trainer battles");
        t.add("evolve_any_hard", ChallengeType.EVOLVE_POKEMON, "*", 4, 6, "Evolve %d Pokémon");
        t.add("hatch_any_hard", ChallengeType.HATCH_EGG, "*", 3, 4, "Hatch %d Pokémon eggs");
    }

    private static void expert(Tier t) {
        t.until(39, "mine_any_expert", ChallengeType.MINE_BLOCK, "*", 4096, 8, "Mine %d blocks");
        t.from(VETERAN, "mine_any_expert_veteran", ChallengeType.MINE_BLOCK, "*", 6144, 8, "Mine %d blocks");
        t.add("mine_deep_rock_expert", ChallengeType.MINE_BLOCK, mc("deepslate", "tuff"), 2560, 5,
                "Mine %d Deepslate or Tuff");
        t.add("mine_ores_expert", ChallengeType.MINE_BLOCK, OVERWORLD_ORES, 448, 7, "Mine %d Overworld ores");
        t.add("mine_diamond_ore_expert", ChallengeType.MINE_BLOCK, ore("diamond"), 24, 6, "Mine %d Diamond Ore");
        t.add("mine_logs_expert", ChallengeType.MINE_BLOCK, LOGS, 1024, 5, "Chop %d logs");
        t.from(20, "mine_emerald_ore", ChallengeType.MINE_BLOCK, ore("emerald"), 16, 3, "Mine %d Emerald Ore");
        t.from(35, "mine_ancient_debris", ChallengeType.MINE_BLOCK, mc("ancient_debris"), 8, 5,
                "Mine %d Ancient Debris");

        t.until(39, "kill_any_expert", ChallengeType.KILL_MOB, "*", 250, 8, "Defeat %d hostile mobs");
        t.from(VETERAN, "kill_any_expert_veteran", ChallengeType.KILL_MOB, "*", 360, 8, "Defeat %d hostile mobs");
        t.add("kill_undead", ChallengeType.KILL_MOB, ZOMBIES + "," + SKELETONS, 180, 6,
                "Defeat %d Zombies or Skeletons of any kind");
        t.add("kill_creeper_expert", ChallengeType.KILL_MOB, mc("creeper"), 50, 4, "Defeat %d Creepers");
        t.from(25, "kill_enderman_expert", ChallengeType.KILL_MOB, mc("enderman"), 60, 4, "Defeat %d Endermen");
        t.from(30, "kill_wither_skeleton", ChallengeType.KILL_MOB, mc("wither_skeleton"), 30, 4,
                "Defeat %d Wither Skeletons");
        t.from(30, "kill_raiders_expert", ChallengeType.KILL_MOB, RAIDERS, 50, 4, "Defeat %d raiders or Witches");
        t.from(50, "kill_boss", ChallengeType.KILL_MOB, mc("wither", "ender_dragon", "warden", "elder_guardian"), 1, 3,
                "Defeat a Wither, Ender Dragon, Warden or Elder Guardian");

        t.add("obtain_diamond", ChallengeType.OBTAIN_ITEM, mc("diamond"), 32, 6, "Collect %d Diamonds");
        t.add("obtain_raw_iron_expert", ChallengeType.OBTAIN_ITEM, mc("raw_iron"), 320, 5, "Collect %d Raw Iron");
        t.add("obtain_wheat_expert", ChallengeType.OBTAIN_ITEM, mc("wheat"), 1024, 4, "Collect %d Wheat");
        t.add("obtain_fish_expert", ChallengeType.OBTAIN_ITEM, FISH, 144, 4, "Collect %d raw fish");
        t.from(30, "obtain_blaze_rod_expert", ChallengeType.OBTAIN_ITEM, mc("blaze_rod"), 64, 4,
                "Collect %d Blaze Rods");
        t.from(40, "obtain_ghast_tear", ChallengeType.OBTAIN_ITEM, mc("ghast_tear"), 6, 3, "Collect %d Ghast Tears");
        t.from(50, "obtain_shulker_shell", ChallengeType.OBTAIN_ITEM, mc("shulker_shell"), 8, 3,
                "Collect %d Shulker Shells");

        t.add("craft_anvil_expert", ChallengeType.CRAFT_ITEM, mc("anvil"), 10, 4, "Craft %d Anvils");
        t.from(10, "craft_diamond_armor", ChallengeType.CRAFT_ITEM, mc("diamond_helmet", "diamond_chestplate",
                "diamond_leggings", "diamond_boots"), 6, 4, "Craft %d pieces of Diamond Armor");
        t.from(10, "craft_tnt", ChallengeType.CRAFT_ITEM, mc("tnt"), 12, 4, "Craft %d TNT");
        t.from(60, "craft_beacon", ChallengeType.CRAFT_ITEM, mc("beacon"), 1, 2, "Craft a Beacon");

        t.add("active_150", ChallengeType.ACTIVE_TIME, "*", 150, 6, "Play actively for %d minutes");

        t.add("catch_any_expert", ChallengeType.CATCH_POKEMON, "*", 60, 14, "Catch %d Pokémon");
        t.add("catch_ghost", ChallengeType.CATCH_TYPE, "ghost", 8, 6, "Catch %d Ghost-type Pokémon");
        t.add("catch_dragon", ChallengeType.CATCH_TYPE, "dragon", 4, 5, "Catch %d Dragon-type Pokémon");
        t.add("catch_steel", ChallengeType.CATCH_TYPE, "steel", 6, 5, "Catch %d Steel-type Pokémon");
        t.add("defeat_wild_expert", ChallengeType.DEFEAT_WILD, "*", 110, 11, "Defeat %d wild Pokémon");
        t.add("defeat_npc_expert", ChallengeType.DEFEAT_NPC, "*", 18, 5, "Win %d trainer battles");
        t.add("evolve_any_expert", ChallengeType.EVOLVE_POKEMON, "*", 8, 5, "Evolve %d Pokémon");
        t.add("hatch_any_expert", ChallengeType.HATCH_EGG, "*", 6, 3, "Hatch %d Pokémon eggs");
    }

    private static String mc(String... names) {
        return Stream.of(names).map(name -> "minecraft:" + name).collect(Collectors.joining(","));
    }

    private static String ore(String name) {
        return mc(name + "_ore", "deepslate_" + name + "_ore");
    }

    private record Tier(List<ChallengeTemplate> pool, String name) {

        void add(String id, ChallengeType type, String target, int amount, int weight, String description) {
            band(1, Integer.MAX_VALUE, id, type, target, amount, weight, description);
        }

        void from(int minLevel, String id, ChallengeType type, String target, int amount, int weight,
                  String description) {
            band(minLevel, Integer.MAX_VALUE, id, type, target, amount, weight, description);
        }

        void until(int maxLevel, String id, ChallengeType type, String target, int amount, int weight,
                   String description) {
            band(1, maxLevel, id, type, target, amount, weight, description);
        }

        private void band(int minLevel, int maxLevel, String id, ChallengeType type, String target, int amount,
                          int weight, String description) {
            pool.add(new ChallengeTemplate(id, type, target, amount, weight,
                    String.format(Locale.ROOT, description, amount), name, minLevel, maxLevel));
        }
    }
}
