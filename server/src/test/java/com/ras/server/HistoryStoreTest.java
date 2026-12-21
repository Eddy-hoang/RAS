package com.ras.server;

import com.ras.common.dto.History;
import com.ras.common.protocol.*;
import com.ras.common.serialization.JsonCodec;
import com.ras.server.network.ServerListener;
import com.ras.server.session.SessionManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.net.Socket;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class HistoryStoreTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "RAS_TEST_DB_URL", matches = ".+")
    void readsOnlyMatchingEventsAcrossRestart() throws Exception {
        String url = System.getenv("RAS_TEST_DB_URL");
        String client = "test-%_" + UUID.randomUUID();
        var query = new History.Query(client, "All", 0, 253402300799999L, Long.MAX_VALUE);
        try (var store = new HistoryStore(url)) {
            ServerListener listener = new ServerListener(0, new SessionManager(), null, store);
            listener.start();
            try {
                try (var socket = new Socket("localhost", listener.localPort())) {
                    var out = socket.getOutputStream();
                    FrameCodec.writeFrame(out, new Frame(FrameType.CONTROL, CommandType.SESSION_HELLO, client.getBytes()));
                    for (var name : new String[]{"bad/path", "editor.exe"}) {
                        FrameCodec.writeFrame(out, new Frame(FrameType.DATA, CommandType.APPLICATION_USAGE,
                                JsonCodec.toJsonBytes(new History.Usage(name, 10))));
                    }
                }
                for (int i = 0; i < 100 && store.find(query).size() < 3; i++) Thread.sleep(30);
                try (var socket = new Socket("localhost", listener.localPort())) {
                    socket.setSoTimeout(5000);
                    FrameCodec.writeFrame(socket.getOutputStream(), new Frame(FrameType.CONTROL,
                            CommandType.HISTORY_REQUEST, JsonCodec.toJsonBytes(query)));
                    var events = JsonCodec.fromJson(FrameCodec.readFrame(socket.getInputStream()).getPayload(), History.Event[].class);
                    assertEquals(3, events.length);
                    assertEquals("editor.exe", events[1].action());
                }
            } finally {
                listener.stop();
            }
            store.record(100, client, "Console", "TEST", "Forwarded", 1);
            store.record(100, client, "Application", "expired.exe", "Shared", 1);
            assertEquals(4, store.find(query).size());
            store.purgeExpiredApplications();
            try (var connection = java.sql.DriverManager.getConnection(url, System.getenv().getOrDefault("RAS_DB_USER", "ras"),
                    System.getenv().getOrDefault("RAS_DB_PASSWORD", ""));
                 var statement = connection.prepareStatement("SELECT count(*) FROM ras_history WHERE client_id = ?")) {
                statement.setString(1, client);
                try (var rows = statement.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals(4, rows.getInt(1));
                }
            }
        }
        try (var store = new HistoryStore(url)) {
            assertEquals(4, store.find(query).size());
            assertEquals(1, store.find(new History.Query(client, "Console", 100, 101, Long.MAX_VALUE)).size());
            assertTrue(store.find(new History.Query(client, "Console", 0, 100, Long.MAX_VALUE)).isEmpty());
        }
    }
}
