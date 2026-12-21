package com.ras.server;

import com.ras.common.dto.History.Event;
import com.ras.common.dto.History.Query;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class HistoryStore implements AutoCloseable {
    private final String url;
    private Connection connection;

    public synchronized void purgeExpiredApplications() {
        if (url == null) return;
        try (var statement = db().createStatement()) {
            statement.executeUpdate("""
                    DELETE FROM ras_history WHERE category = 'Application'
                      AND occurred_at < CURRENT_TIMESTAMP - INTERVAL '720 hours'
                    """);
        } catch (SQLException e) {
            LoggerFactory.getLogger(HistoryStore.class).error("Could not expire app reports, SQL state {}", e.getSQLState());
        }
    }

    public HistoryStore(String url) throws SQLException, IOException {
        this.url = url;
        if (url != null) {
            try (var schema = HistoryStore.class.getResourceAsStream("/history.sql");
                 var statement = db().createStatement()) {
                statement.execute(new String(schema.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
    }

    private Connection db() throws SQLException {
        if (url == null) throw new SQLException("Set RAS_DB_URL on the server");
        if (connection == null || connection.isClosed()) {
            var properties = new java.util.Properties();
            properties.setProperty("user", System.getenv().getOrDefault("RAS_DB_USER", "ras"));
            properties.setProperty("password", System.getenv().getOrDefault("RAS_DB_PASSWORD", ""));
            properties.setProperty("connectTimeout", "3");
            properties.setProperty("socketTimeout", "5");
            connection = DriverManager.getConnection(url, properties);
        }
        return connection;
    }

    public synchronized void record(long time, String client, String category, String action,
                                    String result, long duration) {
        if (url == null) return;
        try (var insert = db().prepareStatement("""
                INSERT INTO ras_history(occurred_at,client_id,category,action,result,duration_ms)
                VALUES (?,?,?,?,?,?)
                """)) {
            insert.setTimestamp(1, new Timestamp(time));
            insert.setString(2, client);
            insert.setString(3, category);
            insert.setString(4, action);
            insert.setString(5, result);
            insert.setLong(6, Math.max(0, duration));
            insert.executeUpdate();
        } catch (SQLException e) {
            LoggerFactory.getLogger(HistoryStore.class).error("History write failed, SQL state {}", e.getSQLState());
        }
    }

    public synchronized List<Event> find(Query q) throws SQLException {
        List<Event> events = new ArrayList<>();
        try (var select = db().prepareStatement("""
                SELECT * FROM ras_history
                WHERE occurred_at >= ? AND occurred_at < ? AND id < ?
                  AND (category <> 'Application' OR occurred_at >= CURRENT_TIMESTAMP - INTERVAL '720 hours')
                  AND strpos(lower(client_id),lower(?)) > 0 AND (? = 'All' OR category = ?)
                ORDER BY id DESC LIMIT 101
                """)) {
            select.setTimestamp(1, new Timestamp(q.from()));
            select.setTimestamp(2, new Timestamp(q.until()));
            select.setLong(3, q.beforeId());
            select.setString(4, q.client());
            select.setString(5, q.category());
            select.setString(6, q.category());
            try (var rows = select.executeQuery()) {
                while (rows.next()) {
                    events.add(new Event(rows.getLong("id"), rows.getTimestamp("occurred_at").getTime(),
                            rows.getString("client_id"), rows.getString("category"), rows.getString("action"),
                            rows.getString("result"), rows.getLong("duration_ms")));
                }
            }
        }
        return events;
    }

    @Override
    public synchronized void close() throws SQLException {
        if (connection != null) connection.close();
    }
}
