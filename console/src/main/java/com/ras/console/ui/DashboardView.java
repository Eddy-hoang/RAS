package com.ras.console.ui;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.*;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

public class DashboardView extends ScrollPane {
    private final Label agentCount = new Label("—");
    private final Label connection = new Label("Connecting");
    private final Label lastRefresh = new Label("Not yet");
    private final Label dataStatus = new Label("Waiting for the server connection.");

    public DashboardView(Consumer<String> onNavigate) {
        getStyleClass().add("page-scroll");
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        VBox content = new VBox(24);
        content.getStyleClass().add("workspace-page");
        Label title = label("System overview", "page-title");
        Label subtitle = label("Monitor your connection and manage remote agents from one workspace.", "page-description");

        TilePane metrics = new TilePane(16, 16);
        metrics.setPrefColumns(3);
        VBox agents = metric("Registered agents", agentCount, "Latest list returned by the server");
        VBox server = metric("Server connection", connection, "Console to localhost:8090");
        VBox refreshed = metric("Last updated", lastRefresh, "Local time · refresh to get new data");
        metrics.getChildren().addAll(agents, server, refreshed);
        // TilePane wraps naturally; match tile width to the available viewport.
        viewportBoundsProperty().addListener((obs, old, bounds) -> {
            double available = Math.max(0, bounds.getWidth() - 48);
            int columns = available >= 780 ? 3 : available >= 500 ? 2 : 1;
            double width = Math.max(0, Math.floor((available - (columns - 1) * 16) / columns) - 1);
            metrics.setPrefTileWidth(width);
            for (VBox card : new VBox[]{agents, server, refreshed}) card.setPrefWidth(width);
        });

        dataStatus.getStyleClass().add("page-description");
        dataStatus.setWrapText(true);
        Button manage = new Button("Manage agents");
        manage.getStyleClass().add("primary-button");
        manage.setOnAction(event -> onNavigate.accept("CLIENTS"));
        Button activity = new Button("View activity log");
        activity.setOnAction(event -> onNavigate.accept("AUDIT"));
        FlowPane actions = new FlowPane(12, 12, manage, activity);

        VBox checks = new VBox(16,
                label("Monitoring availability", "section-title"),
                label("Only reported data appears as a measured status.", "page-description"),
                availability("Security verification", "Not checked", "This overview does not run security checks."),
                availability("Audit integrity", "Not checked", "No hash-chain verification result has been received."),
                availability("CPU and memory", "Unavailable", "Resource telemetry is not provided to this overview."));
        checks.getStyleClass().add("surface-panel");
        content.getChildren().addAll(new VBox(8, title, subtitle), metrics, dataStatus, actions, checks);
        setContent(content);
    }

    private VBox metric(String title, Label value, String description) {
        value.getStyleClass().add("metric-value");
        value.setMinWidth(0);
        VBox card = new VBox(12, label(title, "metric-title"), value, label(description, "page-description"));
        card.getStyleClass().add("metric-card");
        card.setMinWidth(0);
        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    private VBox availability(String title, String status, String description) {
        FlowPane row = new FlowPane(12, 8, label(title, "section-label"), label(status, "status-badge"));
        VBox item = new VBox(6, row, label(description, "page-description"));
        item.getStyleClass().add("availability-row");
        return item;
    }

    private Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        return label;
    }

    public void updateMetrics(int count) {
        agentCount.setText(String.valueOf(count));
        lastRefresh.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        dataStatus.setText(count == 0 ? "No agents registered. Start an agent, then refresh the list."
                : "Agent list updated. Open Manage agents to inspect session states.");
    }

    public void updateServerStatus(boolean connected) {
        connection.setText(connected ? "Connected" : "Disconnected");
        if (!connected) {
            agentCount.setText("—");
            dataStatus.setText("Server unavailable. Previously loaded information may be out of date.");
        }
    }

    public void showRefreshError() {
        dataStatus.setText("Could not refresh agents. Previously loaded information may be out of date.");
    }
}
