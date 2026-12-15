package com.betterleveling.storage;

import com.betterleveling.core.storage.StorageException;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/** Embedded sqlite-jdbc in a private child-first loader, never jarJar/include: a nested org.sqlite module clashes with other mods. */
final class SqliteDriver {

    static final String EMBEDDED_JAR = "/META-INF/embedded/sqlite-jdbc.jar";
    static final String DRIVER_CLASS = "org.sqlite.JDBC";

    private static final List<String> PARENT_ONLY = List.of("java.", "javax.", "org.slf4j.");
    private static final String ISOLATED = "org.sqlite.";

    private static Driver driver;

    private SqliteDriver() {
    }

    static Connection connect(Path file) throws SQLException {
        String url = "jdbc:sqlite:" + file;
        Connection connection = driver().connect(url, new Properties());
        if (connection == null) {
            throw new SQLException("sqlite-jdbc rejected " + url);
        }
        return connection;
    }

    /** Loaded once per JVM: the class loader, and so the native library, outlives world reloads. */
    static synchronized Driver driver() {
        if (driver == null) {
            driver = load(cacheDirectory());
        }
        return driver;
    }

    static Driver load(Path cacheDirectory) {
        try {
            Path jar = extract(cacheDirectory);
            ClassLoader loader = new ChildFirstLoader(jar.toUri().toURL(), SqliteDriver.class.getClassLoader());
            Class<?> type = Class.forName(DRIVER_CLASS, true, loader);
            return (Driver) type.getDeclaredConstructor().newInstance();
        } catch (IOException e) {
            throw new StorageException(StorageException.Kind.FAILED, "cannot extract the embedded SQLite driver", e);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            throw new StorageException(StorageException.Kind.FAILED, "cannot load the embedded SQLite driver", e);
        }
    }

    /** Extracts the embedded jar to {@code sqlite-jdbc-<sha256>.jar}, reusing an existing file with that content. */
    static Path extract(Path cacheDirectory) throws IOException {
        byte[] bytes;
        try (InputStream in = SqliteDriver.class.getResourceAsStream(EMBEDDED_JAR)) {
            if (in == null) {
                throw new IOException(EMBEDDED_JAR + " is missing from the mod jar");
            }
            bytes = in.readAllBytes();
        }
        String hash = sha256(bytes);
        Path target = cacheDirectory.resolve("sqlite-jdbc-" + hash + ".jar");
        if (matches(target, hash)) {
            return target;
        }
        Files.createDirectories(cacheDirectory);
        Path temp = Files.createTempFile(cacheDirectory, "sqlite-jdbc-", ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            if (!matches(target, hash)) {
                throw e;
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        return target;
    }

    private static Path cacheDirectory() {
        return Path.of(System.getProperty("java.io.tmpdir"), "betterleveling");
    }

    private static boolean matches(Path file, String hash) throws IOException {
        return Files.isRegularFile(file) && sha256(Files.readAllBytes(file)).equals(hash);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    /** org.sqlite.* and all resources come from the jar first; java.*, javax.* and org.slf4j.* only from the parent. */
    static final class ChildFirstLoader extends URLClassLoader {

        static {
            registerAsParallelCapable();
        }

        ChildFirstLoader(URL jar, ClassLoader parent) {
            super("betterleveling-sqlite", new URL[]{jar}, parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (PARENT_ONLY.stream().anyMatch(name::startsWith)) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> type = findLoadedClass(name);
                if (type == null) {
                    try {
                        type = findClass(name);
                    } catch (ClassNotFoundException e) {
                        if (name.startsWith(ISOLATED)) {
                            throw e;
                        }
                        type = getParent().loadClass(name);
                    }
                }
                if (resolve) {
                    resolveClass(type);
                }
                return type;
            }
        }

        @Override
        public URL getResource(String name) {
            URL own = findResource(name);
            return own != null ? own : super.getResource(name);
        }

        @Override
        public Enumeration<URL> getResources(String name) throws IOException {
            List<URL> own = Collections.list(findResources(name));
            List<URL> parent = getParent() == null ? List.of() : Collections.list(getParent().getResources(name));
            return Collections.enumeration(Stream.concat(own.stream(), parent.stream()).toList());
        }
    }
}
