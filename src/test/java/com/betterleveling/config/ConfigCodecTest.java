package com.betterleveling.config;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.progression.XpSource;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigCodecTest {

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
        assertEquals(400, root.getAsJsonObject("xp").get("globalDailyCap").getAsLong());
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
        assertEquals(defaults.daily(), config.daily());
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
    void emptyObjectYieldsDefaults() throws ConfigException {
        assertEquals(BetterLevelingConfig.defaults(), ConfigCodec.fromJson("{}"));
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
    void crossFieldValidationIsRejected() {
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigCodec.fromJson("""
                {"cosmetics": {"catalog": []}}
                """));
        assertTrue(e.getMessage().startsWith("$: "), e.getMessage());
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
}
