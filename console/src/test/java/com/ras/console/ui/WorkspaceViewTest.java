package com.ras.console.ui;

import javafx.application.Platform;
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
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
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
    void historyShowsSelectedRecordAndClearsPreviousResults() throws Exception {
        onFxThread(() -> {
            HistoryView history = new HistoryView();
            SidebarView sidebar = new SidebarView(key -> {});
            sidebar.setActiveNav("HISTORY");
            BorderPane root = new BorderPane(history, new HeaderView(() -> {}), null, null, sidebar);
            Scene scene = new Scene(root, 1200, 750);
            CyberpunkTheme.applyTheme(scene);
            history.showEvents(new com.ras.common.dto.History.Event[] {
                new com.ras.common.dto.History.Event(3, 1788477000000L, "lab-01", "Application", "idea64.exe", "Shared", 120000),
                new com.ras.common.dto.History.Event(2, 1788476900000L, "lab-01", "Console", "PROCESS_LIST_REQUEST", "Forwarded", 4),
                new com.ras.common.dto.History.Event(1, 1788476800000L, "lab-01", "Connection", "Connected", "192.0.2.10", 0)
            }, true);
            root.applyCss();
            root.layout();
            Label detail = (Label) history.lookup(".history-detail");
            assertTrue(detail.getText().contains("idea64.exe"));
            snapshot(root, "history");
            root.resize(850, 600);
            root.layout();
            snapshot(root, "history-compact");
            history.showEvents(new com.ras.common.dto.History.Event[0], true);
            assertFalse(detail.getText().contains("idea64.exe"));
        });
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
