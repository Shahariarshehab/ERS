package com.emergency;

import com.emergency.config.DatabaseConfig;
import java.sql.*;
import java.util.*;

final class Database implements AutoCloseable {
    private final Connection connection;

    Database(DatabaseConfig config) throws SQLException {
        connection = DriverManager.getConnection(config.url(), config.username(), config.password());
    }

    static class Row extends LinkedHashMap<String, Object> {
        String text(String key) { return Objects.toString(get(key), ""); }
        long id(String key) { return Long.parseLong(text(key)); }
        double number(String key) { return Double.parseDouble(text(key)); }
        boolean yes(String key) { return "1".equals(text(key)) || "true".equalsIgnoreCase(text(key)); }
    }

    interface Work { void run() throws SQLException; }

    // The four-role demo serializes writes on one permanent row, even across desktop clients.
    synchronized void write(Work work) throws SQLException {
        connection.setAutoCommit(false);
        try {
            one("SELECT role_id FROM roles WHERE role_name='ADMIN' FOR UPDATE");
            work.run();
            connection.commit();
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private void bind(PreparedStatement statement, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            statement.setObject(i + 1, args[i]);
        }
    }

    synchronized long execute(String sql, Object... args) throws SQLException {
        try (var ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, args);
            ps.executeUpdate();
            try (var keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : 0;
            }
        }
    }

    synchronized List<Row> rows(String sql, Object... args) throws SQLException {
        List<Row> result = new ArrayList<>();
        try (var ps = connection.prepareStatement(sql)) {
            bind(ps, args);
            try (var rs = ps.executeQuery()) {
                var meta = rs.getMetaData();
                while (rs.next()) {
                    Row row = new Row();
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        row.put(meta.getColumnLabel(i), rs.getObject(i));
                    }
                    result.add(row);
                }
            }
        }
        return result;
    }

    Row one(String sql, Object... args) throws SQLException {
        var result = rows(sql, args);
        check(!result.isEmpty(), "Record unavailable. Refresh and try again.");
        return result.getFirst();
    }

    boolean exists(String sql, Object... args) throws SQLException {
        return !rows(sql, args).isEmpty();
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }

    void audit(long user, String action, String type, long id, String detail) throws SQLException {
        execute("INSERT INTO audit_logs(actor_user_id,action_type,entity_type,entity_id,details) VALUES(?,?,?,?,?)",
                user, action, type, id, detail);
    }

    public void close() throws SQLException { connection.close(); }
}
