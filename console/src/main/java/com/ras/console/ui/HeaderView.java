package com.ras.console.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

public class HeaderView extends HBox {
    private final Label connectionStatus = new Label("Connecting…");
    private final Label agentCount = new Label("Agents: —");
    private final Button refresh = new Button("Refresh agents");

    public HeaderView(Runnable onRefresh) {
        getStyleClass().add("app-header");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(16);
        Label brand = new Label("RAS / Console");
        brand.getStyleClass().add("brand-title");
        connectionStatus.getStyleClass().add("status-badge");
        connectionStatus.setMinWidth(Region.USE_PREF_SIZE);
        agentCount.getStyleClass().add("page-description");
        agentCount.setMinWidth(Region.USE_PREF_SIZE);
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        refresh.setOnAction(event -> { if (onRefresh != null) onRefresh.run(); });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        getChildren().addAll(brand, spacer, connectionStatus, agentCount, refresh);
    }

    public void updateServerStatus(boolean connected, String address) {
        connectionStatus.setText(connected ? "Connected" : "Disconnected");
        connectionStatus.getStyleClass().removeAll("state-active", "state-closed");
        connectionStatus.getStyleClass().add(connected ? "state-active" : "state-closed");
        connectionStatus.setTooltip(new Tooltip(connected ? "Server: " + address : "Server connection unavailable"));
        if (!connected) agentCount.setText("Agents: —");
    }

    public void setLoading(boolean loading) {
        refresh.setDisable(loading);
    }

    public void updateActiveClientsCount(int count) {
        agentCount.setText("Agents: " + count);
    }
}
