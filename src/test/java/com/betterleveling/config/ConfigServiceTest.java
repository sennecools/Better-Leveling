package com.betterleveling.config;

import com.betterleveling.core.config.BetterLevelingConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigServiceTest {

    @TempDir
    Path dir;

    @Test
    void missingFileIsCreatedWithDefaults() throws Exception {
        Path file = dir.resolve("config/betterleveling/config.json");
        ConfigService service = ConfigService.load(file);
        assertTrue(Files.isRegularFile(file));
        assertEquals(BetterLevelingConfig.defaults(), service.current());
        assertEquals(file.toAbsolutePath(), service.file());
        assertEquals(BetterLevelingConfig.defaults(), ConfigCodec.fromJson(Files.readString(file)));
        assertTrue(Files.notExists(file.resolveSibling("config.json.tmp")));
    }

    @Test
    void existingFileIsNeverRewritten() throws Exception {
        Path file = dir.resolve("config.json");
        String partial = "{\"xp\": {\"loginXp\": 30}}";
        Files.writeString(file, partial, StandardCharsets.UTF_8);
        ConfigService service = ConfigService.load(file);
        assertEquals(30, service.current().xp().loginXp());
        assertEquals(partial, Files.readString(file));
    }

    @Test
    void invalidFileFailsLoad() throws IOException {
        Path file = dir.resolve("config.json");
        Files.writeString(file, "{\"xp\": {\"loginXp\": -5}}", StandardCharsets.UTF_8);
        ConfigException e = assertThrows(ConfigException.class, () -> ConfigService.load(file));
        assertTrue(e.getMessage().startsWith("config.json: $.xp: "), e.getMessage());
    }

    @Test
    void reloadAppliesChanges() throws Exception {
        Path file = dir.resolve("config.json");
        ConfigService service = ConfigService.load(file);
        Files.writeString(file, "{\"xp\": {\"globalDailyCap\": 900}}", StandardCharsets.UTF_8);
        BetterLevelingConfig reloaded = service.reload();
        assertEquals(900, reloaded.xp().globalDailyCap());
        assertSame(reloaded, service.current());
    }

    @Test
    void failedReloadKeepsCurrent() throws Exception {
        Path file = dir.resolve("config.json");
        ConfigService service = ConfigService.load(file);
        BetterLevelingConfig before = service.current();
        Files.writeString(file, "{\"progression\": {\"maxLevel\": 1}}", StandardCharsets.UTF_8);
        assertThrows(ConfigException.class, service::reload);
        assertSame(before, service.current());
        Files.delete(file);
        assertThrows(ConfigException.class, service::reload);
        assertSame(before, service.current());
    }
}
