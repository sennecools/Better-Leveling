package com.betterleveling.config;

import com.betterleveling.core.config.BetterLevelingConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;

/** Owns config/betterleveling/config.json; only runtime uses it. CONTRACTS.md section 4. */
public final class ConfigService {

    private final Path file;
    private volatile BetterLevelingConfig current;

    private ConfigService(Path file, BetterLevelingConfig current) {
        this.file = file;
        this.current = current;
    }

    public static ConfigService load(Path file) throws ConfigException {
        Objects.requireNonNull(file, "file");
        Path absolute = file.toAbsolutePath();
        try {
            Path dir = absolute.getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            if (Files.notExists(absolute)) {
                BetterLevelingConfig defaults = BetterLevelingConfig.defaults();
                writeAtomically(absolute, ConfigCodec.toJson(defaults) + System.lineSeparator());
                return new ConfigService(absolute, defaults);
            }
        } catch (IOException e) {
            throw new ConfigException("cannot create " + absolute + ": " + e.getMessage(), e);
        }
        return new ConfigService(absolute, read(absolute));
    }

    public Path file() {
        return file;
    }

    public BetterLevelingConfig current() {
        return current;
    }

    public BetterLevelingConfig reload() throws ConfigException {
        BetterLevelingConfig next = read(file);
        current = next;
        return next;
    }

    private static BetterLevelingConfig read(Path file) throws ConfigException {
        String json;
        try {
            json = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ConfigException("cannot read " + file + ": " + e, e);
        }
        try {
            return ConfigCodec.fromJson(json);
        } catch (ConfigException e) {
            throw new ConfigException(file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    private static void writeAtomically(Path file, String content) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
    }
}
