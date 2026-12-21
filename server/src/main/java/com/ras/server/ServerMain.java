package com.ras.server;

import com.ras.server.audit.AuditLogger;
import com.ras.server.network.ServerListener;
import com.ras.server.service.CommandDispatcher;
import com.ras.server.service.HeartbeatService;
import com.ras.server.service.ScreenRelayService;
import com.ras.server.session.SessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ServerMain {
    private static final Logger log = LoggerFactory.getLogger(ServerMain.class);
    public static final int DEFAULT_PORT = 8090;

    public static void main(String[] args) {
        log.info("Starting SRAP Server (Secure Remote Administration Platform)...");
        try {
            SessionManager sessionManager = new SessionManager();
            String dbUrl = System.getenv("RAS_DB_URL");
            if (dbUrl == null) log.warn("History disabled. Set RAS_DB_URL to enable PostgreSQL.");
            HistoryStore history = new HistoryStore(dbUrl);
            if (dbUrl != null) log.info("PostgreSQL history storage ready");
            AuditLogger auditLogger = new AuditLogger("logs/audit.log", history);
            ScreenRelayService screenRelayService = new ScreenRelayService();
            CommandDispatcher commandDispatcher = new CommandDispatcher(sessionManager, auditLogger, screenRelayService);
            HeartbeatService heartbeatService = new HeartbeatService(sessionManager, 15000);

            ServerListener listener = new ServerListener(DEFAULT_PORT, sessionManager, commandDispatcher, history);
            listener.start();
            heartbeatService.start();
            var cleanup = Executors.newSingleThreadScheduledExecutor();
            if (dbUrl != null) {
                cleanup.scheduleWithFixedDelay(history::purgeExpiredApplications, 0, 1, TimeUnit.HOURS);
            }

            log.info("SRAP Server running successfully on port {}. Press Ctrl+C to stop.", DEFAULT_PORT);

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("Shutting down SRAP Server...");
                cleanup.shutdown();
                listener.stop();
                heartbeatService.stop();
                auditLogger.shutdown();
                try {
                    history.close();
                } catch (java.sql.SQLException e) {
                    log.warn("History shutdown failed", e);
                }
            }));
        } catch (Exception e) {
            log.error("Fatal error starting SRAP Server", e);
            System.exit(1);
        }
    }
}
