package com.ras.console.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ClientManagerView extends VBox {
    private final TableView<Map<String, Object>> clientTable = new TableView<>();
    private final ObservableList<Map<String, Object>> clientData = FXCollections.observableArrayList();
    private final FilteredList<Map<String, Object>> filtered = new FilteredList<>(clientData);
    private final Button refresh = new Button("Refresh agents");
    private final Label feedback = new Label("Waiting for the server connection.");
    private final Label count = new Label("No data yet");
    private final Label placeholder = new Label("No agent data yet. Refresh after connecting to the server.");

    public ClientManagerView(Runnable onRefresh) {
        this(onRefresh, null);
    }

    public ClientManagerView(Runnable onRefresh, java.util.function.Consumer<String> openApplications) {
        getStyleClass().add("workspace-page");
        setSpacing(20);
        setMinWidth(0);
        Label title = new Label("Agent management");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Find a registered agent and inspect its latest reported session state.");
        subtitle.getStyleClass().add("page-description");
        subtitle.setWrapText(true);

        TextField search = new TextField();
        search.setId("agent-search");
        search.setPromptText("Search by agent ID or IP address");
        search.setAccessibleText("Search agents by ID or IP address");
        search.setMinWidth(120);
        HBox.setHgrow(search, Priority.ALWAYS);
        search.textProperty().addListener((obs, old, value) -> {
            String query = value.strip().toLowerCase(Locale.ROOT);
            filtered.setPredicate(agent -> text(agent, "clientId").toLowerCase(Locale.ROOT).contains(query)
                    || text(agent, "ipAddress").toLowerCase(Locale.ROOT).contains(query));
            updateCount();
            placeholder.setText(clientData.isEmpty() ? "No agents registered. Start an agent, then refresh."
                    : "No matching agents. Try another ID or IP address.");
        });
        refresh.getStyleClass().add("primary-button");
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        refresh.setOnAction(event -> { if (onRefresh != null) onRefresh.run(); });
        HBox toolbar = new HBox(12, search, refresh);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        TableColumn<Map<String, Object>, String> id = column("Agent ID", "clientId");
        if (openApplications != null) id.setCellFactory(col -> new AgentLinkCell<>(openApplications));
        TableColumn<Map<String, Object>, String> ip = column("IP address", "ipAddress");
        TableColumn<Map<String, Object>, String> state = column("Session state", "state");
        state.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                getStyleClass().removeAll("state-active", "state-warning", "state-closed");
                setText(empty ? null : value);
                if (!empty && value != null) {
                    switch (value) {
                        case "ACTIVE", "AUTHENTICATED" -> getStyleClass().add("state-active");
                        case "CONNECTING", "STALE" -> getStyleClass().add("state-warning");
                        case "CLOSED" -> getStyleClass().add("state-closed");
                        default -> { }
                    }
                }
            }
        });
        clientTable.getColumns().setAll(id, ip, state);
        clientTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        SortedList<Map<String, Object>> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(clientTable.comparatorProperty());
        clientTable.setItems(sorted);
        clientTable.setAccessibleText("Registered agents and reported session states");
        clientTable.getStyleClass().add("agent-table");
        placeholder.setWrapText(true);
        placeholder.setMaxWidth(360);
        placeholder.getStyleClass().add("page-description");
        clientTable.setPlaceholder(placeholder);
        VBox.setVgrow(clientTable, Priority.ALWAYS);

        feedback.getStyleClass().add("page-description");
        feedback.setWrapText(true);
        count.getStyleClass().add("page-description");
        getChildren().addAll(new VBox(8, title, subtitle), toolbar, feedback, clientTable, count);
    }

    private TableColumn<Map<String, Object>, String> column(String title, String key) {
        TableColumn<Map<String, Object>, String> column = new TableColumn<>(title);
        column.setCellValueFactory(data -> new SimpleStringProperty(text(data.getValue(), key)));
        column.setMinWidth(120);
        return column;
    }

    private static String text(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? "Unknown" : value.toString();
    }

    public void setLoading(boolean loading) {
        refresh.setDisable(loading);
        refresh.setText(loading ? "Refreshing…" : "Refresh agents");
        if (loading) {
            feedback.setText("Fetching the latest agent list…");
            feedback.getStyleClass().remove("error-text");
        }
    }

    public void showError(String message) {
        setLoading(false);
        feedback.setText(message + (clientData.isEmpty() ? "" : " Showing the previous list; states may be out of date."));
        if (!feedback.getStyleClass().contains("error-text")) feedback.getStyleClass().add("error-text");
        if (clientData.isEmpty()) placeholder.setText("Agent data is unavailable. Check the server connection and retry.");
    }

    public void updateClients(List<Map<String, Object>> list) {
        clientData.setAll(list);
        setLoading(false);
        feedback.getStyleClass().remove("error-text");
        feedback.setText("Agent list updated. Session states reflect the last refresh.");
        placeholder.setText(list.isEmpty() ? "No agents registered. Start an agent, then refresh."
                : "No matching agents. Try another ID or IP address.");
        updateCount();
    }

    private void updateCount() {
        count.setText(filtered.size() + " of " + clientData.size() + " agents");
    }

    public int getClientCount() {
        return clientData.size();
    }
}
