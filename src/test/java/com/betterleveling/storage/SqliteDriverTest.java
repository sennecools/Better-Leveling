package com.betterleveling.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteDriverTest {

    @TempDir
    Path dir;

    @Test
    void driverIsLoadedOnlyFromTheEmbeddedJar() throws Exception {
        Driver driver = SqliteDriver.driver();
        assertSame(driver, SqliteDriver.driver());
        assertEquals(SqliteDriver.DRIVER_CLASS, driver.getClass().getName());
        ClassLoader loader = assertInstanceOf(SqliteDriver.ChildFirstLoader.class, driver.getClass().getClassLoader());
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName(SqliteDriver.DRIVER_CLASS, false, SqliteDriverTest.class.getClassLoader()));
        URL own = loader.getResource("org/sqlite/JDBC.class");
        assertNotNull(own);
        assertTrue(own.toString().contains("sqlite-jdbc-"), own.toString());
        assertSame(Driver.class, loader.loadClass("java.sql.Driver"));
        assertSame(org.slf4j.Logger.class, loader.loadClass("org.slf4j.Logger"));
    }

    @Test
    void opensARealWalDatabase() throws Exception {
        Path file = dir.resolve("wal.sqlite");
        try (Connection writer = SqliteDriver.connect(file); Statement s = writer.createStatement()) {
            try (ResultSet rs = s.executeQuery("PRAGMA journal_mode = WAL")) {
                assertTrue(rs.next());
                assertEquals("wal", rs.getString(1));
            }
            s.execute("CREATE TABLE t (id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
            s.execute("INSERT INTO t (name) VALUES ('alice'), ('bob')");
            assertTrue(Files.exists(dir.resolve("wal.sqlite-wal")));
            try (Connection reader = SqliteDriver.connect(file); Statement r = reader.createStatement();
                 ResultSet rs = r.executeQuery("SELECT count(*), group_concat(name) FROM t")) {
                assertTrue(rs.next());
                assertEquals(2, rs.getInt(1));
                assertEquals("alice,bob", rs.getString(2));
            }
        }
    }

    @Test
    void extractionIsCachedByContentHash() throws Exception {
        Path first = SqliteDriver.extract(dir);
        assertTrue(first.getFileName().toString().matches("sqlite-jdbc-[0-9a-f]{64}\\.jar"));
        long size = Files.size(first);
        assertEquals(first, SqliteDriver.extract(dir));
        Files.writeString(first, "truncated");
        assertEquals(first, SqliteDriver.extract(dir));
        assertEquals(size, Files.size(first));
        try (var files = Files.list(dir)) {
            assertEquals(1, files.count());
        }
    }
}
