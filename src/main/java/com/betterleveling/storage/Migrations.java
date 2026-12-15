package com.betterleveling.storage;

import com.betterleveling.core.storage.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Versioned schema in schema_migrations; CONTRACTS.md 5.1 and 5.2. */
final class Migrations {

    record Migration(int version, String name, List<String> statements) {
        Migration {
            if (version < 1) {
                throw new IllegalArgumentException("version must be positive: " + version);
            }
            Objects.requireNonNull(name, "name");
            statements = List.copyOf(statements);
        }
    }

    private record Applied(int version, String name) {
    }

    private record Backup(Path file, int version, String stamp) {
    }

    static final int KEPT_BACKUPS = 3;

    private static final Logger LOG = LoggerFactory.getLogger(Migrations.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
            .withZone(ZoneOffset.UTC);

    static final Migration V1_INITIAL = new Migration(1, "initial", List.of(
            """
            CREATE TABLE player_progression (
              player_uuid TEXT PRIMARY KEY,
              last_known_name TEXT NOT NULL,
              level INTEGER NOT NULL CHECK (level >= 1),
              xp INTEGER NOT NULL CHECK (xp >= 0),
              total_xp INTEGER NOT NULL CHECK (total_xp >= 0),
              created_at INTEGER NOT NULL,
              updated_at INTEGER NOT NULL)""",
            "CREATE INDEX idx_progression_name ON player_progression(last_known_name COLLATE NOCASE)",
            """
            CREATE TABLE xp_daily_ledger (
              player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              day TEXT NOT NULL,
              source TEXT NOT NULL,
              xp INTEGER NOT NULL CHECK (xp >= 0),
              events INTEGER NOT NULL CHECK (events >= 0),
              PRIMARY KEY (player_uuid, day, source))""",
            "CREATE INDEX idx_ledger_day ON xp_daily_ledger(day)",
            """
            CREATE TABLE quest_payouts (
              player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              quest_id TEXT NOT NULL,
              tier INTEGER NOT NULL,
              xp INTEGER NOT NULL CHECK (xp >= 0),
              day TEXT NOT NULL,
              paid_at INTEGER NOT NULL,
              PRIMARY KEY (player_uuid, quest_id))""",
            """
            CREATE TABLE daily_days (
              player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              day TEXT NOT NULL,
              rerolls_used INTEGER NOT NULL CHECK (rerolls_used >= 0),
              PRIMARY KEY (player_uuid, day))""",
            """
            CREATE TABLE daily_assignments (
              player_uuid TEXT NOT NULL,
              day TEXT NOT NULL,
              slot INTEGER NOT NULL CHECK (slot >= 0),
              template_id TEXT NOT NULL,
              type TEXT NOT NULL,
              target TEXT NOT NULL,
              description TEXT NOT NULL,
              required INTEGER NOT NULL CHECK (required > 0),
              progress INTEGER NOT NULL CHECK (progress >= 0),
              bonus INTEGER NOT NULL CHECK (bonus IN (0, 1)),
              xp_reward INTEGER NOT NULL CHECK (xp_reward >= 0),
              coin_reward INTEGER NOT NULL CHECK (coin_reward >= 0),
              paid INTEGER NOT NULL CHECK (paid IN (0, 1)),
              PRIMARY KEY (player_uuid, day, slot),
              FOREIGN KEY (player_uuid, day) REFERENCES daily_days(player_uuid, day) ON DELETE CASCADE)""",
            """
            CREATE TABLE cosmetics_owned (
              player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              cosmetic_id TEXT NOT NULL,
              source TEXT NOT NULL,
              acquired_at INTEGER NOT NULL,
              PRIMARY KEY (player_uuid, cosmetic_id))""",
            """
            CREATE TABLE cosmetics_loadout (
              player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              category TEXT NOT NULL,
              cosmetic_id TEXT NOT NULL,
              PRIMARY KEY (player_uuid, category))""",
            """
            CREATE TABLE cosmetic_toggles (
              player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              toggle TEXT NOT NULL,
              PRIMARY KEY (player_uuid, toggle))""",
            """
            CREATE TABLE perk_grants (
              player_uuid TEXT PRIMARY KEY REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              admin_claim_chunks INTEGER NOT NULL CHECK (admin_claim_chunks >= 0),
              admin_force_load_chunks INTEGER NOT NULL CHECK (admin_force_load_chunks >= 0),
              level_claim_chunks INTEGER NOT NULL CHECK (level_claim_chunks >= 0),
              level_force_load_chunks INTEGER NOT NULL CHECK (level_force_load_chunks >= 0),
              level_homes INTEGER NOT NULL CHECK (level_homes >= 0),
              written_claim_chunks INTEGER NOT NULL CHECK (written_claim_chunks >= 0),
              written_force_load_chunks INTEGER NOT NULL CHECK (written_force_load_chunks >= 0),
              prewrite_claim_chunks INTEGER CHECK (prewrite_claim_chunks >= 0),
              prewrite_force_load_chunks INTEGER CHECK (prewrite_force_load_chunks >= 0),
              updated_at INTEGER NOT NULL,
              CHECK ((prewrite_claim_chunks IS NULL) = (prewrite_force_load_chunks IS NULL)))""",
            """
            CREATE TABLE coin_transactions (
              idempotency_key TEXT PRIMARY KEY,
              player_uuid TEXT NOT NULL REFERENCES player_progression(player_uuid) ON DELETE CASCADE,
              purpose TEXT NOT NULL,
              target TEXT NOT NULL,
              amount INTEGER NOT NULL CHECK (amount > 0),
              status TEXT NOT NULL,
              attempts INTEGER NOT NULL CHECK (attempts >= 0),
              created_at INTEGER NOT NULL,
              updated_at INTEGER NOT NULL)""",
            "CREATE INDEX idx_coin_pending ON coin_transactions(status, created_at)",
            "CREATE INDEX idx_coin_player ON coin_transactions(player_uuid, purpose, created_at)"));

    static final List<Migration> ALL = List.of(V1_INITIAL);

    private Migrations() {
    }

    /** Brings the schema up to the last migration; StorageException(FAILED) on any problem. */
    static void apply(Sql sql, Path databaseFile, Clock clock, List<Migration> migrations) {
        validate(migrations);
        sql.execute("CREATE TABLE IF NOT EXISTS schema_migrations (version INTEGER PRIMARY KEY, "
                + "name TEXT NOT NULL, applied_at INTEGER NOT NULL)");
        List<Applied> applied = sql.list("SELECT version, name FROM schema_migrations ORDER BY version",
                row -> new Applied(row.getInt("version"), row.getString("name")));
        int latest = migrations.get(migrations.size() - 1).version();
        int current = 0;
        for (Applied a : applied) {
            if (a.version() < 1) {
                throw failed("schema_migrations holds invalid version " + a.version());
            }
            if (a.version() > latest) {
                throw failed("database schema v" + a.version() + " is newer than supported v" + latest);
            }
            Migration known = migrations.get(a.version() - 1);
            if (!known.name().equals(a.name())) {
                throw failed("schema_migrations v" + a.version() + " is '" + a.name() + "', expected '"
                        + known.name() + "'");
            }
            current = a.version();
        }
        if (applied.size() != current) {
            throw failed("schema_migrations has gaps below v" + current);
        }
        if (current == latest) {
            return;
        }
        if (current > 0) {
            backup(sql, databaseFile, current, clock);
        }
        for (Migration migration : migrations.subList(current, migrations.size())) {
            run(sql, migration, clock.millis());
            LOG.info("Applied database migration v{} {}", migration.version(), migration.name());
        }
    }

    private static void validate(List<Migration> migrations) {
        if (migrations.isEmpty()) {
            throw new IllegalArgumentException("no migrations");
        }
        for (int i = 0; i < migrations.size(); i++) {
            if (migrations.get(i).version() != i + 1) {
                throw new IllegalArgumentException("migration versions must be 1..n in order");
            }
        }
    }

    private static void run(Sql sql, Migration migration, long now) {
        sql.execute("BEGIN IMMEDIATE");
        try {
            for (String statement : migration.statements()) {
                sql.execute(statement);
            }
            sql.update("INSERT INTO schema_migrations (version, name, applied_at) VALUES (?, ?, ?)",
                    migration.version(), migration.name(), now);
            sql.execute("COMMIT");
        } catch (RuntimeException e) {
            rollbackQuietly(sql, e);
            throw failed("migration v" + migration.version() + " " + migration.name() + " failed", e);
        }
    }

    private static void rollbackQuietly(Sql sql, RuntimeException cause) {
        try {
            sql.execute("ROLLBACK");
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
        }
    }

    private static void backup(Sql sql, Path databaseFile, int current, Clock clock) {
        Path target = backupPath(databaseFile, current, clock);
        try {
            sql.execute("VACUUM INTO '" + target.toAbsolutePath().toString().replace("'", "''") + "'");
        } catch (RuntimeException e) {
            throw failed("could not back up database to " + target, e);
        }
        LOG.info("Backed up database schema v{} to {}", current, target);
        pruneBackups(databaseFile);
    }

    static Path backupPath(Path databaseFile, int version, Clock clock) {
        return databaseFile.resolveSibling(databaseFile.getFileName() + ".v" + version + "-"
                + STAMP.format(clock.instant()) + ".bak");
    }

    static void pruneBackups(Path databaseFile) {
        Pattern pattern = Pattern.compile(Pattern.quote(databaseFile.getFileName().toString())
                + "\\.v(\\d+)-(\\d{14})\\.bak");
        List<Backup> backups = new ArrayList<>();
        try (DirectoryStream<Path> dir = Files.newDirectoryStream(databaseFile.toAbsolutePath().getParent())) {
            for (Path file : dir) {
                parse(pattern, file).ifPresent(backups::add);
            }
        } catch (IOException e) {
            LOG.warn("Could not list database backups next to {}", databaseFile, e);
            return;
        }
        backups.sort(Comparator.comparing(Backup::stamp).thenComparingInt(Backup::version).reversed());
        for (Backup old : backups.subList(Math.min(KEPT_BACKUPS, backups.size()), backups.size())) {
            try {
                Files.deleteIfExists(old.file());
            } catch (IOException e) {
                LOG.warn("Could not delete old database backup {}", old.file(), e);
            }
        }
    }

    private static Optional<Backup> parse(Pattern pattern, Path file) {
        Matcher m = pattern.matcher(file.getFileName().toString());
        if (!m.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Backup(file, Integer.parseInt(m.group(1)), m.group(2)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static StorageException failed(String message) {
        return new StorageException(StorageException.Kind.FAILED, message);
    }

    private static StorageException failed(String message, Throwable cause) {
        return new StorageException(StorageException.Kind.FAILED, message, cause);
    }
}
