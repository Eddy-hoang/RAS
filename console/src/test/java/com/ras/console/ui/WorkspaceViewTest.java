package com.ras.console.ui;

import javafx.application.Platform;
import com.ras.common.dto.History;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.TilePane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceViewTest {
    @BeforeAll
    static void startToolkit() throws Exception {
        FutureTask<Void> started = new FutureTask<>(() -> null);
        Platform.startup(started);
        started.get(10, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    private void onFxThread(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @Test
    @SuppressWarnings("unchecked")
    void agentSearchKeepsServerStatesAndSorting() throws Exception {
        onFxThread(() -> {
            ClientManagerView view = new ClientManagerView(() -> {});
            new Scene(view, 900, 600);
            view.updateClients(List.of(
                    Map.of("clientId", "beta", "ipAddress", "10.0.0.2", "state", "STALE"),
                    Map.of("clientId", "alpha", "ipAddress", "10.0.0.1", "state", "ACTIVE")));
            TableView<Map<String, Object>> table = (TableView<Map<String, Object>>) view.lookup(".table-view");
            TextField search = (TextField) view.lookup("#agent-search");
            search.setText(" BETA ");
            assertEquals(1, table.getItems().size());
            assertEquals("STALE", table.getColumns().get(2).getCellData(0));
            search.setText("10.0.0.1");
            assertEquals("alpha", table.getItems().getFirst().get("clientId"));
            search.clear();
            table.getSortOrder().add(table.getColumns().getFirst());
            assertEquals("alpha", table.getItems().getFirst().get("clientId"));
            search.setText("missing");
            assertTrue(table.getItems().isEmpty());
            assertEquals(2, view.getClientCount());
            assertTrue(((Label) table.getPlaceholder()).getText().contains("No matching"));
            view.updateClients(List.of());
            assertTrue(((Label) table.getPlaceholder()).getText().contains("No agents registered"));
        });
    }

    @Test
    void loadingAndErrorsPreserveDataAndAllowRetry() throws Exception {
        onFxThread(() -> {
            ClientManagerView view = new ClientManagerView(() -> {});
            new Scene(view, 900, 600);
            view.updateClients(List.of(Map.of("clientId", "alpha")));
            view.setLoading(true);
            Button refresh = (Button) view.lookup(".primary-button");
            assertTrue(refresh.isDisabled());
            view.showError("Connection lost.");
            assertFalse(refresh.isDisabled());
            assertEquals(1, view.getClientCount());
            assertTrue(((Label) view.lookup(".error-text")).getText().contains("out of date"));
            view.updateClients(List.of());
            assertNull(view.lookup(".error-text"));
        });
    }

    @Test
    void dashboardWrapsAndNavigatesWithoutClaimingVerification() throws Exception {
        onFxThread(() -> {
            AtomicReference<String> destination = new AtomicReference<>();
            DashboardView view = new DashboardView(destination::set);
            HeaderView header = new HeaderView(() -> {});
            header.updateServerStatus(false, null);
            BorderPane root = new BorderPane(view, header, null, null, new SidebarView(key -> {}));
            Scene scene = new Scene(root, 1200, 750);
            CyberpunkTheme.applyTheme(scene);
            root.applyCss();
            root.layout();
            root.layout();
            TilePane metrics = (TilePane) view.lookup("TilePane");
            assertNotNull(metrics);
            assertEquals(metrics.getChildren().getFirst().getLayoutY(), metrics.getChildren().get(2).getLayoutY());
            assertTrue(view.lookupAll(".status-badge").stream().allMatch(node ->
                    List.of("Not checked", "Unavailable").contains(((Label) node).getText())));
            ((Button) view.lookup(".primary-button")).fire();
            assertEquals("CLIENTS", destination.get());
            view.updateServerStatus(false);
            assertTrue(view.lookupAll(".metric-value").stream().anyMatch(node -> ((Label) node).getText().equals("Disconnected")));
            snapshot(root, "overview-wide");
            root.resize(850, 600);
            root.layout();
            root.layout();
            assertTrue(metrics.getChildren().get(2).getLayoutY() > metrics.getChildren().getFirst().getLayoutY());
            assertTrue(metrics.getBoundsInParent().getMaxX() <= view.getViewportBounds().getWidth());
            snapshot(root, "overview-compact");
        });
    }

    @Test
    void agentTableRendersReportedStates() throws Exception {
        onFxThread(() -> {
            ClientManagerView view = new ClientManagerView(() -> {});
            view.updateClients(List.of(
                    Map.of("clientId", "lab-workstation-01", "ipAddress", "192.0.2.10", "state", "ACTIVE"),
                    Map.of("clientId", "lab-workstation-02", "ipAddress", "192.0.2.11", "state", "STALE"),
                    Map.of("clientId", "lab-workstation-03", "ipAddress", "192.0.2.12", "state", "CLOSED")));
            HeaderView header = new HeaderView(() -> {});
            header.updateServerStatus(true, "localhost:8090");
            header.updateActiveClientsCount(3);
            SidebarView sidebar = new SidebarView(key -> {});
            sidebar.setActiveNav("CLIENTS");
            BorderPane root = new BorderPane(view, header, null, null, sidebar);
            Scene scene = new Scene(root, 1200, 750);
            CyberpunkTheme.applyTheme(scene);
            root.applyCss();
            root.layout();
            assertNotNull(view.lookup(".state-warning"));
            assertNotNull(view.lookup(".state-closed"));
            snapshot(root, "agents");
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void applicationHistoryGroupsReportsAndFiltersByExactMachineAndAppSubstring() throws Exception {
        onFxThread(() -> {
            HistoryView history = new HistoryView();
            SidebarView sidebar = new SidebarView(key -> {});
            sidebar.setActiveNav("HISTORY");
            HeaderView header = new HeaderView(() -> {});
            header.updateServerStatus(true, "localhost:8090");
            header.updateActiveClientsCount(1);
            BorderPane root = new BorderPane(history, header, null, null, sidebar);
            CyberpunkTheme.applyTheme(new Scene(root, 1200, 750));
            var now = java.time.ZonedDateTime.of(2026, 12, 21, 21, 30, 0, 0, java.time.ZoneId.systemDefault());
            long time = now.toInstant().toEpochMilli();
            history.update(List.of(new History.Event(1, time, "lab-02", "Connection", "Disconnected", "", 0)),
                    List.of(report(2, time - 3600000, "lab-01", "idea64.exe"),
                            report(3, time, "lab-01", "idea64.exe"),
                            report(4, time - 2000, "lab-010", "other.exe"),
                            report(5, time - 86400000, "lab-01", "chrome.exe"),
                            report(6, time - 172800000, "lab-01", "notepad.exe"),
                            report(7, time - 2592000001L, "lab-01", "expired.exe")), now.toInstant());
            root.applyCss();
            root.layout();
            var agents = (ListView<String>) history.lookup("#history-agents");
            var timeline = (ListView<HistoryView.Row>) history.lookup("#application-timeline");
            assertEquals(List.of("lab-01", "lab-010", "lab-02"), agents.getItems());
            var rows = timeline.getItems();
            assertEquals(7, rows.size());
            assertTrue(rows.get(0).date().startsWith("Hôm nay"));
            assertEquals("21:30:00", rows.get(1).time());
            assertEquals("20:30:00", rows.get(2).time());
            assertTrue(rows.get(3).date().startsWith("Hôm qua"));
            assertEquals("19/12/2026", rows.get(5).date());
            snapshot(root, "history");
            root.resize(850, 600);
            root.layout();
            snapshot(root, "history-compact");
            TextField search = (TextField) history.lookup("#history-search");
            search.setText(" IDEA ");
            assertEquals(3, rows.size());
            search.setText("other");
            assertTrue(rows.isEmpty());
            history.selectApplications("lab-010");
            assertEquals("other.exe", rows.getLast().app());
            agents.getSelectionModel().select("lab-02");
            assertTrue(rows.isEmpty());
            assertTrue(((Label) timeline.getPlaceholder()).getText().contains("lab-02"));
        });
    }

    private static History.Event report(long id, long time, String agent, String app) {
        return new History.Event(id, time, agent, "Application", app, "Shared", 1000);
    }

    @Test
    void agentAndActivityLinksSelectMachineAndKeepSessionLogsSeparate() throws Exception {
        var query = new History.Query("", "All", 0, HistoryClient.END, Long.MAX_VALUE);
        var events = AuditLogView.activityPage(query, q -> new History.Event[]{
                report(3, 1000, "lab-01", "app.exe"),
                new History.Event(2, 1000, "ALL", "Console", "CLIENT_LIST_REQUEST", "SUCCESS", 2),
                new History.Event(1, 500, "lab-01", "Connection", "Connected", "192.0.2.1", 0)
        });
        assertEquals(2, events.length);
        onFxThread(() -> {
            var history = new HistoryView();
            var machines = (ListView<?>) history.lookup("#history-agents");
            var agents = new ClientManagerView(() -> {}, history::selectApplications);
            var root = new BorderPane(agents);
            CyberpunkTheme.applyTheme(new Scene(root, 980, 600));
            agents.updateClients(List.of(Map.of("clientId", "lab-02", "state", "ACTIVE")));
            root.applyCss();
            root.layout();
            ((Hyperlink) agents.lookup(".agent-link")).fire();
            assertEquals("lab-02", machines.getSelectionModel().getSelectedItem());
            var activity = new AuditLogView(history::selectApplications);
            root.setCenter(activity);
            activity.showEvents(events, true);
            root.applyCss();
            root.layout();
            assertEquals(1, activity.lookupAll(".agent-link").size());
            ((Hyperlink) activity.lookup(".agent-link")).fire();
            assertEquals("lab-01", machines.getSelectionModel().getSelectedItem());
            activity.appendLog("Local message");
            ((ToggleButton) activity.lookup(".toggle-button")).fire();
            var session = (TextArea) activity.lookup(".text-area");
            assertTrue(session.isVisible());
            assertTrue(session.getText().contains("Local message"));
        });
    }

    @Test
    void visibleHistoryPollsWithoutLosingSearchOrDuplicatingOlderReports() throws Exception {
        var updated = new CountDownLatch(1);
        var polls = new AtomicInteger();
        var view = new AtomicReference<HistoryView>();
        long now = System.currentTimeMillis();
        onFxThread(() -> {
            var history = new HistoryView(query -> {
                if (query.category().equals("Connection")) return new History.Event[0];
                var old = report(1, now, "lab-01", "idea.exe");
                if (polls.incrementAndGet() == 1) return new History.Event[]{old};
                return new History.Event[]{report(3, now + 2, "lab-01", "other.exe"),
                        report(2, now + 1, "lab-01", "idea64.exe"), old};
            });
            view.set(history);
            history.setVisible(false);
            new Scene(history, 850, 600);
            history.selectApplications("lab-01");
            ((TextField) history.lookup("#history-search")).setText("idea");
            var timeline = (ListView<?>) history.lookup("#application-timeline");
            timeline.getItems().addListener((javafx.beans.InvalidationListener) change -> {
                if (timeline.getItems().size() == 3) updated.countDown();
            });
            history.setVisible(true);
        });
        try {
            assertTrue(updated.await(10, TimeUnit.SECONDS));
            onFxThread(() -> {
                var history = view.get();
                var rows = ((ListView<?>) history.lookup("#application-timeline")).getItems();
                assertEquals("idea64.exe", ((HistoryView.Row) rows.get(1)).app());
                assertEquals("idea.exe", ((HistoryView.Row) rows.get(2)).app());
                assertEquals("idea", ((TextField) history.lookup("#history-search")).getText());
            });
        } finally {
            onFxThread(() -> view.get().setVisible(false));
        }
    }

    @Test
    void pagesUntilPreviousPollAndRejectsRepeatedCursors() throws Exception {
        var first = java.util.stream.LongStream.range(0, 101)
                .mapToObj(i -> report(103 - i, 1000, "lab", "app.exe")).toArray(History.Event[]::new);
        HistoryClient.Reader reader = query -> {
            assertEquals("Application", query.category());
            if (query.beforeId() == Long.MAX_VALUE) return first;
            assertEquals(3, query.beforeId());
            return new History.Event[]{report(2, 1000, "lab", "app.exe"), report(1, 1000, "lab", "app.exe")};
        };
        assertEquals(103, HistoryClient.since(reader, "Application", 0, 0).size());
        assertEquals(2, HistoryClient.since(reader, "Application", 0, 101).size());
        assertThrows(java.io.IOException.class, () -> HistoryClient.since(q -> first, "Application", 0, 0));
    }

    private void snapshot(BorderPane root, String name) {
        if (!Boolean.getBoolean("ras.ui.snapshots")) return;
        try {
            WritableImage image = root.snapshot(null, null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++) {
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
            Path output = Path.of("target", "ui-previews", name + ".png");
            Files.createDirectories(output.getParent());
            ImageIO.write(png, "png", output.toFile());
        } catch (Exception e) {
            throw new AssertionError("Could not render UI preview", e);
        }
    }
}
