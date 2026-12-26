package com.betterleveling.config;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.config.DailyConfig.Reward;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.progression.XpSource;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigCodecTest {

    /** Reward values and challenges as written by release 1.0.0; the sections without rewards are left out. */
    private static final String RELEASE_1_0_0 = """
            {"configVersion":1,
             "xp":{"globalDailyCap":400,
              "sourceDailyCaps":{"LOGIN":20,"ACTIVE_TIME":120,"QUEST":160,
               "DAILY_CHALLENGE":105,"DAILY_BONUS":60,"MINING":60,"COMBAT":60,"COBBLEMON":100},
              "loginXp":20,"dailyChallengeXp":35,"dailyBonusXp":60},
             "daily":{"resetZone":"UTC","picksPerDay":3,"rerollsPerDay":1,"rerollPrice":10000,
              "bonusPrice":25000,"challengeCoins":0,"bonusCoins":0,"questChallengeWeight":15,"retentionDays":7,
              "templates":[
               {"id":"craft_bread","type":"CRAFT_ITEM","target":"minecraft:bread",
                "amount":16,"weight":10,"description":"Craft 16 Bread"},
               {"id":"craft_torch","type":"CRAFT_ITEM","target":"minecraft:torch",
                "amount":64,"weight":8,"description":"Craft 64 Torches"},
               {"id":"craft_any","type":"CRAFT_ITEM","target":"*",
                "amount":64,"weight":6,"description":"Craft 64 items"},
               {"id":"obtain_raw_iron","type":"OBTAIN_ITEM","target":"minecraft:raw_iron",
                "amount":16,"weight":8,"description":"Collect 16 Raw Iron"},
               {"id":"obtain_wheat","type":"OBTAIN_ITEM","target":"minecraft:wheat",
                "amount":32,"weight":6,"description":"Collect 32 Wheat"},
               {"id":"obtain_coal","type":"OBTAIN_ITEM","target":"minecraft:coal",
                "amount":24,"weight":6,"description":"Collect 24 Coal"},
               {"id":"mine_any","type":"MINE_BLOCK","target":"*",
                "amount":256,"weight":10,"description":"Mine 256 blocks"},
               {"id":"mine_stone","type":"MINE_BLOCK","target":"minecraft:stone",
                "amount":128,"weight":6,"description":"Mine 128 Stone"},
               {"id":"mine_coal_ore","type":"MINE_BLOCK","target":"minecraft:coal_ore",
                "amount":12,"weight":5,"description":"Mine 12 Coal Ore"},
               {"id":"kill_any","type":"KILL_MOB","target":"*",
                "amount":25,"weight":10,"description":"Defeat 25 mobs"},
               {"id":"kill_zombie","type":"KILL_MOB","target":"minecraft:zombie",
                "amount":15,"weight":6,"description":"Defeat 15 Zombies"},
               {"id":"kill_skeleton","type":"KILL_MOB","target":"minecraft:skeleton",
                "amount":15,"weight":6,"description":"Defeat 15 Skeletons"},
               {"id":"kill_creeper","type":"KILL_MOB","target":"minecraft:creeper",
                "amount":8,"weight":4,"description":"Defeat 8 Creepers"},
               {"id":"active_30","type":"ACTIVE_TIME","target":"*",
                "amount":30,"weight":8,"description":"Play actively for 30 minutes"},
               {"id":"catch_any","type":"CATCH_POKEMON","target":"*",
                "amount":5,"weight":10,"description":"Catch 5 Pokémon"},
               {"id":"catch_water","type":"CATCH_TYPE","target":"water",
                "amount":3,"weight":5,"description":"Catch 3 Water-type Pokémon"},
               {"id":"catch_fire","type":"CATCH_TYPE","target":"fire",
                "amount":3,"weight":5,"description":"Catch 3 Fire-type Pokémon"},
               {"id":"catch_grass","type":"CATCH_TYPE","target":"grass",
                "amount":3,"weight":5,"description":"Catch 3 Grass-type Pokémon"},
               {"id":"defeat_wild","type":"DEFEAT_WILD","target":"*",
                "amount":10,"weight":8,"description":"Defeat 10 wild Pokémon"},
               {"id":"defeat_npc","type":"DEFEAT_NPC","target":"*",
                "amount":2,"weight":4,"description":"Win 2 trainer battles"},
               {"id":"evolve_any","type":"EVOLVE_POKEMON","target":"*",
                "amount":1,"weight":4,"description":"Evolve a Pokémon"},
               {"id":"hatch_any","type":"HATCH_EGG","target":"*",
                "amount":1,"weight":3,"description":"Hatch a Pokémon egg"}]}}
            """;

    /** The default catalog of release 1.1.0. */
    private static final Set<String> RELEASE_1_1_0_COSMETICS = Set.of("title_novice", "title_adventurer",
            "title_veteran", "title_champion", "title_legend", "title_mythic", "title_wanderer", "title_builder",
            "title_tamer", "badge_spark", "badge_crown", "badge_mythic", "badge_heart", "badge_sword",
            "gradient_sunset", "gradient_ocean", "gradient_aurora", "gradient_royal", "gradient_ember",
            "gradient_mint", "trail_happy", "trail_flame", "trail_end_rod", "trail_heart", "trail_cherry",
            "trail_soul", "join_herald", "join_storm", "leave_wave", "death_dramatic", "effect_classic",
            "effect_celebration", "effect_mythic");

    private static final String GENERIC_TEMPLATES = """
            {"id": "a", "type": "MINE_BLOCK", "target": "*", "amount": 1, "weight": 1, "description": "A"},
            {"id": "b", "type": "KILL_MOB", "target": "*", "amount": 1, "weight": 1, "description": "B"}
            """;

    @Test
    void defaultsRoundTrip() throws ConfigException {
        BetterLevelingConfig defaults = BetterLevelingConfig.defaults();
        assertEquals(defaults, ConfigCodec.fromJson(ConfigCodec.toJson(defaults)));
    }

    @Test
    void outputIsStableAndSorted() {
        String json = ConfigCodec.toJson(BetterLevelingConfig.defaults());
        assertEquals(json, ConfigCodec.toJson(BetterLevelingConfig.defaults()));
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        assertEquals(List.of("configVersion", "progression", "xp", "daily", "cosmetics", "presentation",
                "integrations", "storage"), new ArrayList<>(root.keySet()));
        JsonObject caps = root.getAsJsonObject("xp").getAsJsonObject("sourceDailyCaps");
        assertEquals(List.of("LOGIN", "ACTIVE_TIME", "QUEST", "DAILY_CHALLENGE", "DAILY_BONUS", "MINING", "COMBAT",
                "COBBLEMON"), new ArrayList<>(caps.keySet()));
        List<String> blocks = new ArrayList<>(root.getAsJsonObject("xp").getAsJsonObject("mining")
                .getAsJsonObject("blocks").keySet());
        assertEquals(blocks.stream().sorted().toList(), blocks);
        assertTrue(json.contains("\"★\""), "star icons are written unescaped");
        assertEquals(650, root.getAsJsonObject("xp").get("globalDailyCap").getAsLong());
        assertEquals(Set.of("medium", "hard", "expert"),
                root.getAsJsonObject("daily").getAsJsonObject("tierRewards").keySet());
    }

    @Test
    void partialFileMergesOntoDefaults() throws ConfigException {
        BetterLevelingConfig config = ConfigCodec.fromJson("""
                {"configVersion": 1,
                 "xp": {"globalDailyCap": 500, "sourceDailyCaps": {"QUEST": 200},
                        "mining": {"blocks": {"minecraft:stone": 1}}},
                 "progression": {"curveBase": 150}}
                """);
        BetterLevelingConfig defaults = BetterLevelingConfig.defaults();
        assertEquals(500, config.xp().globalDailyCap());
        assertEquals(200, config.xp().dailyCap(XpSource.QUEST));
        assertEquals(20, config.xp().dailyCap(XpSource.LOGIN));
        assertEquals(1L, config.xp().mining().blocks().get("minecraft:stone"));
        assertEquals(8L, config.xp().mining().blocks().get("minecraft:diamond_ore"));
        assertEquals(150, config.progression().curveBase());
        assertEquals(defaults.progression().milestones(), config.progression().milestones());
        assertEquals(defaults.daily().templates(), config.daily().templates());
    }

    @Test
    void arraysReplaceDefaults() throws ConfigException {
        BetterLevelingConfig config = ConfigCodec.fromJson("""
                {"xp": {"quests": {"tierXp": [3, 6], "diminishing": [{"count": 5, "percent": 100}]}}}
                """);
        assertEquals(List.of(3L, 6L), config.xp().quests().tierXp());
        assertEquals(1, config.xp().quests().diminishing().size());
    }

    @Test
    void emptyObjectYieldsDefaultsWithPreTierRewards() throws ConfigException {
        BetterLevelingConfig defaults = BetterLevelingConfig.defaults();
        BetterLevelingConfig config = ConfigCodec.fromJson("{}");
        assertPreTierRewards(config);
        assertEquals(defaults.daily().templates(), config.daily().templates());
        assertEquals(defaults.xp().mining(), config.xp().mining());
        assertEquals(defaults.progression(), config.progression());
        assertEquals(defaults.cosmetics(), config.cosmetics());
        assertEquals(defaults.presentation(), config.presentation());
        assertEquals(defaults.integrations(), config.integrations());
        assertEquals(defaults.storage(), config.storage());
    }

    @Test
    void release100ConfigKeepsItsRewardsAndChallenges() throws ConfigException {
        BetterLevelingConfig config = ConfigCodec.fromJson(RELEASE_1_0_0);
        assertPreTierRewards(config);
        DailyConfig daily = config.daily();
        assertEquals(10_000, daily.rerollPrice());
        assertEquals(1, daily.freeRerollsPerDay());
        assertEquals(22, daily.templates().size());
        assertEquals(new ChallengeTemplate("craft_bread", ChallengeType.CRAFT_ITEM, "minecraft:bread", 16, 10,
                "Craft 16 Bread"), daily.templates().get(0));
        for (ChallengeTemplate template : daily.templates()) {
            assertEquals("medium", daily.tierFor(template.id()), template.id());
            assertTrue(template.eligibleAt(1) && template.eligibleAt(Integer.MAX_VALUE), template.id());
        }
        assertEquals(config, ConfigCodec.fromJson(ConfigCodec.toJson(config)));
    }

    @Test
    void customPreTierRewardsAreKept() throws ConfigException {
        BetterLevelingConfig config = ConfigCodec.fromJson("""
                {"xp": {"dailyBonusXp": 75, "sourceDailyCaps": {"DAILY_CHALLENGE": 500}},
                 "daily": {"bonusCoins": 9, "challengeCoins": 4}}
                """);
        assertEquals(75, config.xp().dailyBonusXp());
        assertEquals(500, config.xp().dailyCap(XpSource.DAILY_CHALLENGE));
        assertEquals(60, config.xp().dailyCap(XpSource.DAILY_BONUS));
        assertEquals(9, config.daily().bonusCoins());
        assertEquals(4, config.daily().challengeCoins());
        assertEquals(Map.of(), config.daily().tierRewards());
    }

    @Test
    void onlyDeclaredTierRewardsApply() throws ConfigException {
        BetterLevelingConfig defaults = BetterLevelingConfig.defaults();
        BetterLevelingConfig config = ConfigCodec.fromJson("""
                {"daily": {"tierRewards": {"hard": {"xp": 70, "coins": 1500}}}}
                """);
        assertEquals(Map.of("hard", new Reward(70, 1_500)), config.daily().tierRewards());
        assertEquals(defaults.xp(), config.xp());
        assertEquals(defaults.daily().bonusCoins(), config.daily().bonusCoins());
        assertEquals(Map.of(), ConfigCodec.fromJson("{\"daily\": {\"tierRewards\": {}}}").daily().tierRewards());
    }

    @Test
    void invalidTierRewardsAreRejected() {
        for (String reward : List.of("{\"xp\": 70}", "{\"coins\": 70}", "{}", "{\"xp\": null, \"coins\": 1}",
                "null", "70")) {
            assertRejected("{\"daily\": {\"tierRewards\": {\"hard\": " + reward + "}}}", "$.daily.tierRewards.hard: ");
        }
        for (String reward : List.of("{\"xp\": -1, \"coins\": 1}", "{\"xp\": 1, \"coins\": -1}",
                "{\"xp\": \"lots\", \"coins\": 1}")) {
            assertRejected("{\"daily\": {\"tierRewards\": {\"hard\": " + reward + "}}}", "$.daily.tierRewards.");
        }
        assertRejected("{\"daily\": {\"tierRewards\": null}}", "$.daily.tierRewards: ");
        for (String tier : List.of("HARD", "legendary")) {
            assertRejected("{\"daily\": {\"tierRewards\": {\"" + tier + "\": {\"xp\": 1, \"coins\": 1}}}}",
                    "$.daily: ");
        }
    }

    @Test
    void templateTiersAndLevelBandsAreRead() throws ConfigException {
        DailyConfig daily = ConfigCodec.fromJson(withTemplate("*",
                ", \"tier\": \"expert\", \"minLevel\": 20, \"maxLevel\": 40")).daily();
        ChallengeTemplate template = daily.templates().get(0);
        assertEquals("expert", daily.tierFor("custom"));
        assertEquals(List.of(false, true, true, false), List.of(template.eligibleAt(19), template.eligibleAt(20),
                template.eligibleAt(40), template.eligibleAt(41)));
        ChallengeTemplate open = ConfigCodec.fromJson(withTemplate("*", ", \"tier\": \"hard\", \"minLevel\": 20"))
                .daily().templates().get(0);
        assertEquals("hard", open.tier());
        assertEquals(Integer.MAX_VALUE, open.maxLevel());
    }

    @Test
    void invalidTemplateTiersAndLevelBandsAreRejected() {
        for (String fields : List.of("\"tier\": \"HARD\"", "\"tier\": \"easy\"", "\"minLevel\": 0",
                "\"minLevel\": 30, \"maxLevel\": 20", "\"maxLevel\": 0")) {
            assertRejected(withTemplate("*", ", " + fields), "$.daily.templates[0]: ");
        }
        assertRejected(withTemplate("*", ", \"minLevel\": \"low\""), "$.daily.templates[0].minLevel: ");
    }

    @Test
    void listTargetsAreReadAndValidated() throws ConfigException {
        String target = "minecraft:stone,#minecraft:logs";
        BetterLevelingConfig config = ConfigCodec.fromJson(withTemplate("minecraft:stone, #minecraft:logs", ""));
        assertEquals(target, config.daily().templates().get(0).target());
        assertEquals(config, ConfigCodec.fromJson(ConfigCodec.toJson(config)));
        for (String invalid : List.of("minecraft:stone,", "minecraft:stone,*", "stone,dirt", "#")) {
            assertRejected(withTemplate(invalid, ""), "$.daily.templates[0]: ");
        }
    }

    @Test
    void unknownKeysAreIgnored() throws ConfigException {
        BetterLevelingConfig config = ConfigCodec.fromJson("""
                {"properties": "legacy", "xp": {"loginXp": 25, "bogus": 1}}
                """);
        assertEquals(25, config.xp().loginXp());
        assertEquals(List.of("$.properties", "$.xp.bogus", "$.cosmetics.catalog[0].extra"),
                ConfigCodec.unknownKeys(JsonParser.parseString("""
                        {"properties": 1, "xp": {"bogus": 1, "mining": {"blocks": {"mod:new_ore": 3}}},
                         "cosmetics": {"catalog": [{"id": "x", "extra": true}]}}
                        """)));
    }

    @Test
    void typeErrorNamesFieldPath() {
        ConfigException e = assertThrows(ConfigException.class,
                () -> ConfigCodec.fromJson("{\"xp\": {\"loginXp\": \"lots\"}}"));
        assertTrue(e.getMessage().startsWith("$.xp.loginXp: "), e.getMessage());
    }

    @Test
    void validationFailureNamesPath() {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("""
                {"xp": {"activeTime": {"intervalMinutes": 0}}}
                """));
        assertTrue(e.getMessage().startsWith("$.xp.activeTime: "), e.getMessage());
        assertTrue(e.getMessage().contains("intervalMinutes"), e.getMessage());
    }

    @Test
    void listElementFailureNamesIndex() {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("""
                {"xp": {"quests": {"diminishing": [{"count": 10, "percent": 100}, {"count": 0, "percent": 50}]}}}
                """));
        assertTrue(e.getMessage().startsWith("$.xp.quests.diminishing[1]: "), e.getMessage());
    }

    @Test
    void unknownEnumIsRejected() {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("""
                {"xp": {"sourceDailyCaps": {"FISHING": 10}}}
                """));
        assertTrue(e.getMessage().contains("FISHING"), e.getMessage());
    }

    @Test
    void adminCapIsRejected() {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("""
                {"xp": {"sourceDailyCaps": {"ADMIN": 10}}}
                """));
        assertTrue(e.getMessage().startsWith("$.xp: "), e.getMessage());
    }

    @Test
    void nullValueIsRejected() {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("""
                {"daily": {"templates": null}}
                """));
        assertTrue(e.getMessage().startsWith("$.daily: "), e.getMessage());
    }

    @Test
    void omittedMilestonesOnlyGrantCosmeticsOfAnOldCatalog() throws ConfigException {
        List<LevelMilestone> defaults = BetterLevelingConfig.defaults().progression().milestones();
        BetterLevelingConfig config = ConfigCodec.fromJson("{\"cosmetics\": {\"catalog\": " + oldCatalog() + "}}");
        assertEquals(RELEASE_1_1_0_COSMETICS.size(), config.cosmetics().catalog().size());
        assertEquals(defaults.stream().map(m -> withCosmetics(m, m.cosmeticIds().stream()
                .filter(RELEASE_1_1_0_COSMETICS::contains).toList())).toList(), config.progression().milestones());
        assertTrue(defaults.contains(new LevelMilestone(35, 35_000, List.of("badge_moon"), 0, 0, 0)));
        assertTrue(config.progression().milestones().contains(new LevelMilestone(35, 35_000, List.of(), 0, 0, 0)));
        assertTrue(config.progression().milestones().contains(new LevelMilestone(100, 100_000,
                List.of("title_mythic", "badge_mythic", "effect_mythic"), 2, 1, 1)));
    }

    @Test
    void omittedMilestonesAcceptAnEmptyCatalog() throws ConfigException {
        List<LevelMilestone> defaults = BetterLevelingConfig.defaults().progression().milestones();
        BetterLevelingConfig config = ConfigCodec.fromJson("{\"cosmetics\": {\"catalog\": []}}");
        assertEquals(defaults.stream().map(m -> withCosmetics(m, List.of())).toList(),
                config.progression().milestones());
    }

    @Test
    void explicitDanglingMilestoneCosmeticIsRejected() {
        String milestones = """
                "progression": {"milestones": [{"level": 35, "coins": 1, "cosmeticIds": ["%s"],
                  "claimChunks": 0, "forceLoadChunks": 0, "homes": 0}]}
                """;
        assertRejected("{" + milestones.formatted("badge_moon") + ", \"cosmetics\": {\"catalog\": " + oldCatalog()
                + "}}", "$: milestone 35 references unknown cosmetic badge_moon");
        assertRejected("{" + milestones.formatted("nope") + "}", "$: milestone 35 references unknown cosmetic nope");
    }

    @Test
    void wrongVersionAndBadSyntaxAreRejected() {
        assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("{\"configVersion\": 2}"));
        assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("{\"xp\": "));
        assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("[1, 2]"));
        assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("{\"xp\": {\"loginXp\": \"lots\"}}"));
        assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("{\"xp\": {\"loginXp\": -1}}"));
    }

    @Test
    void overflowingCurveIsRejected() {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("""
                {"progression": {"curveQuadraticPermille": 9223372036854775807}}
                """));
        assertTrue(e.getMessage().startsWith("$.progression"), e.getMessage());
    }

    private static void assertPreTierRewards(BetterLevelingConfig config) {
        assertEquals(400, config.xp().globalDailyCap());
        assertEquals(35, config.xp().dailyChallengeXp());
        assertEquals(60, config.xp().dailyBonusXp());
        assertEquals(105, config.xp().dailyCap(XpSource.DAILY_CHALLENGE));
        assertEquals(60, config.xp().dailyCap(XpSource.DAILY_BONUS));
        assertEquals(0, config.daily().challengeCoins());
        assertEquals(0, config.daily().bonusCoins());
        assertEquals(Map.of(), config.daily().tierRewards());
    }

    private static JsonArray oldCatalog() {
        JsonArray old = new JsonArray();
        for (JsonElement cosmetic : JsonParser.parseString(ConfigCodec.toJson(BetterLevelingConfig.defaults()))
                .getAsJsonObject().getAsJsonObject("cosmetics").getAsJsonArray("catalog")) {
            if (RELEASE_1_1_0_COSMETICS.contains(cosmetic.getAsJsonObject().get("id").getAsString())) {
                old.add(cosmetic);
            }
        }
        return old;
    }

    private static LevelMilestone withCosmetics(LevelMilestone m, List<String> cosmeticIds) {
        return new LevelMilestone(m.level(), m.coins(), cosmeticIds, m.claimChunks(), m.forceLoadChunks(), m.homes());
    }

    private static void assertRejected(String json, String path) {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson(json), json);
        assertTrue(e.getMessage().startsWith(path), json + " -> " + e.getMessage());
    }

    private static String withTemplate(String target, String extraFields) {
        return """
                {"daily": {"picksPerDay": 1, "templates": [
                  {"id": "custom", "type": "MINE_BLOCK", "target": "%s", "amount": 1, "weight": 1,
                   "description": "Custom"%s},
                  %s]}}
                """.formatted(target, extraFields, GENERIC_TEMPLATES);
    }
}
