package com.betterleveling.storage;

import com.betterleveling.core.storage.StorageException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The one connection, confined to the DB thread, with cached statements and SQLite error translation. */
final class Sql implements AutoCloseable {

    private static final int SQLITE_READONLY = 8;
    private static final int SQLITE_IOERR = 10;
    private static final int SQLITE_CORRUPT = 11;
    private static final int SQLITE_FULL = 13;
    private static final int SQLITE_CANTOPEN = 14;
    private static final int SQLITE_CONSTRAINT = 19;
    private static final int SQLITE_NOTADB = 26;

    @FunctionalInterface
    interface RowMapper<R> {
        R map(ResultSet row) throws SQLException;
    }

    private final Connection connection;
    private final Map<String, PreparedStatement> statements = new HashMap<>();
    private StorageException fatal;

    Sql(Connection connection) {
        this.connection = connection;
    }

    Connection connection() {
        return connection;
    }

    void execute(String sql) {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw translate(sql, e);
        }
    }

    int update(String sql, Object... args) {
        try {
            PreparedStatement statement = prepare(sql, args);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw translate(sql, e);
        }
    }

    <R> List<R> list(String sql, RowMapper<R> mapper, Object... args) {
        try {
            PreparedStatement statement = prepare(sql, args);
            List<R> rows = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapper.map(rs));
                }
            }
            return rows;
        } catch (SQLException e) {
            throw translate(sql, e);
        }
    }

    <R> Optional<R> one(String sql, RowMapper<R> mapper, Object... args) {
        List<R> rows = list(sql, mapper, args);
        if (rows.size() > 1) {
            throw new StorageException(StorageException.Kind.FAILED, "expected at most one row: " + sql);
        }
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /** The fatal error recorded since the last call, if any; clears it. */
    StorageException takeFatal() {
        StorageException value = fatal;
        fatal = null;
        return value;
    }

    StorageException translate(String context, SQLException e) {
        int code = e.getErrorCode() & 0xFF;
        if (code == SQLITE_CONSTRAINT) {
            return new StorageException(StorageException.Kind.CONSTRAINT, context + ": " + e.getMessage(), e);
        }
        StorageException failure = new StorageException(StorageException.Kind.FAILED,
                context + ": " + e.getMessage(), e);
        if (isFatal(code) && fatal == null) {
            fatal = failure;
        }
        return failure;
    }

    private static boolean isFatal(int primaryCode) {
        return switch (primaryCode) {
            case SQLITE_IOERR, SQLITE_FULL, SQLITE_CORRUPT, SQLITE_NOTADB, SQLITE_CANTOPEN, SQLITE_READONLY -> true;
            default -> false;
        };
    }

    private PreparedStatement prepare(String sql, Object[] args) throws SQLException {
        PreparedStatement statement = statements.get(sql);
        if (statement == null) {
            statement = connection.prepareStatement(sql);
            statements.put(sql, statement);
        } else {
            statement.clearParameters();
        }
        for (int i = 0; i < args.length; i++) {
            bind(statement, i + 1, args[i]);
        }
        return statement;
    }

    private static void bind(PreparedStatement statement, int index, Object value) throws SQLException {
        switch (value) {
            case String s -> statement.setString(index, s);
            case Long l -> statement.setLong(index, l);
            case Integer i -> statement.setInt(index, i);
            case Boolean b -> statement.setInt(index, b ? 1 : 0);
            case UUID u -> statement.setString(index, u.toString());
            case LocalDate d -> statement.setString(index, d.toString());
            case Enum<?> e -> statement.setString(index, e.name());
            case Optional<?> o when o.isEmpty() -> statement.setNull(index, Types.INTEGER);
            case Optional<?> o -> bind(statement, index, o.get());
            case null -> throw new NullPointerException("SQL argument " + index);
            default -> throw new IllegalArgumentException("unsupported SQL argument type: " + value.getClass());
        }
    }

    static UUID uuid(ResultSet row, String column) throws SQLException {
        String text = row.getString(column);
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw corrupt(column, text, e);
        }
    }

    static LocalDate date(ResultSet row, String column) throws SQLException {
        String text = row.getString(column);
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException | NullPointerException e) {
            throw corrupt(column, text, e);
        }
    }

    static <E extends Enum<E>> E enumValue(ResultSet row, String column, Class<E> type) throws SQLException {
        String text = row.getString(column);
        try {
            return Enum.valueOf(type, text);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw corrupt(column, text, e);
        }
    }

    static boolean bool(ResultSet row, String column) throws SQLException {
        return row.getInt(column) != 0;
    }

    private static StorageException corrupt(String column, String text, RuntimeException cause) {
        return new StorageException(StorageException.Kind.FAILED,
                "unreadable value in column " + column + ": " + text, cause);
    }

    @Override
    public void close() throws SQLException {
        SQLException first = null;
        for (PreparedStatement statement : statements.values()) {
            try {
                statement.close();
            } catch (SQLException e) {
                first = first == null ? e : first;
            }
        }
        statements.clear();
        connection.close();
        if (first != null) {
            throw first;
        }
    }
}
