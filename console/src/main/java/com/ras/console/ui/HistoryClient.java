package com.ras.console.ui;

import com.ras.common.dto.History.Event;
import com.ras.common.dto.History.Query;
import com.ras.common.protocol.*;
import com.ras.common.serialization.JsonCodec;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

final class HistoryClient {
    static final long END = 253402300799999L;

    @FunctionalInterface
    interface Reader {
        Event[] read(Query query) throws IOException;
    }

    private HistoryClient() {}

    // Each page contains up to 101 rows, newest ID first. Stop once the previous poll is reached.
    static List<Event> since(Reader reader, String category, long from, long lastId) throws IOException {
        List<Event> events = new ArrayList<>();
        long cursor = Long.MAX_VALUE;
        while (true) {
            Event[] rows = reader.read(new Query("", category, from, END, cursor));
            for (Event row : rows) {
                if (row.id() >= cursor) throw new IOException("Invalid history cursor");
                if (row.id() <= lastId) return events;
                cursor = row.id();
                events.add(row);
            }
            if (rows.length < 101) return events;
        }
    }

    static Event[] readEvents(Query query) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 8090), 3000);
            socket.setSoTimeout(8000);
            FrameCodec.writeFrame(socket.getOutputStream(), new Frame(FrameType.CONTROL,
                    CommandType.HISTORY_REQUEST, JsonCodec.toJsonBytes(query)));
            Frame reply = FrameCodec.readFrame(socket.getInputStream());
            if (reply.getCommandType() == CommandType.ERROR_RESPONSE) {
                String message = new String(reply.getPayload(), java.nio.charset.StandardCharsets.UTF_8);
                throw new IOException(message.isBlank() ? "History storage is unavailable. Start server with start-server.cmd." : message);
            }
            if (reply.getCommandType() != CommandType.HISTORY_RESPONSE) throw new IOException("Unexpected history response. Update the server.");
            return JsonCodec.fromJson(reply.getPayload(), Event[].class);
        }
    }
}
