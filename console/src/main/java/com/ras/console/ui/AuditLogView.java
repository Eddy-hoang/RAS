package com.ras.console.ui;

import com.ras.common.dto.History.Event;
import com.ras.common.dto.History.Query;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.function.Function;

public final class AuditLogView extends VBox {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private final TextField client = new TextField();
    private final DatePicker day = new DatePicker();
    private final ComboBox<String> category = new ComboBox<>();
    private final TableView<Event> table = new TableView<>();
    private final Label status = new Label();
    private final Label detail = new Label("Select an event to see its details.");
    private final Button older = new Button("Load older");
    private final Button apply = new Button("Refresh");
    private final FlowPane filters = new FlowPane(8, 8);
    private long cursor = Long.MAX_VALUE;
    private Query page;
    private final TextArea session = new TextArea();
    private final ToggleButton live = new ToggleButton("This session");

    public AuditLogView(java.util.function.Consumer<String> openApplications) {
        super(15);
        getStyleClass().addAll("workspace-page", "history");
        Label title = new Label("Activity log");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Agent connections and console actions");
        subtitle.getStyleClass().add("page-description");
        category.getItems().addAll("All", "Connection", "Console");
        category.setValue("All");
        category.setAccessibleText("Event type");
        client.setPromptText("Search agent");
        client.setAccessibleText("Agent name");
        client.setPrefWidth(158);
        client.setOnAction(e -> refresh());
        day.setPromptText("Any date");
        day.setAccessibleText("Event date");
        day.setEditable(false);
        day.setPrefWidth(150);
        Button reset = new Button("Reset");
        reset.setOnAction(e -> {
            client.clear();
            category.setValue("All");
            day.setValue(null);
            refresh();
        });
        apply.getStyleClass().add("primary-button");
        apply.setOnAction(e -> refresh());
        filters.setAlignment(Pos.CENTER_LEFT);
        filters.getChildren().addAll(client, category, day, apply, reset);
        table.getStyleClass().add("agent-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No history loaded"));
        column("Time", 150, e -> TIME.format(Instant.ofEpochMilli(e.time())));
        column("Agent", 140, Event::client).setCellFactory(col -> new AgentLinkCell<>(openApplications));
        column("Type", 110, Event::category);
        column("Event", 200, Event::action);
        column("Result / IP", 140, Event::result);
        column("Duration", 95, AuditLogView::duration);
        table.getColumns().get(2).visibleProperty().bind(widthProperty().greaterThan(800));
        table.getColumns().get(4).visibleProperty().bind(widthProperty().greaterThan(800));
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, event) -> {
            if (event == null) {
                detail.setText("Select an event to see its details.");
                return;
            }
            detail.setText(Instant.ofEpochMilli(event.time()).atZone(ZoneId.systemDefault()).toLocalDateTime()
                    + "   /   " + event.client() + "   /   " + event.category()
                    + "   /   " + event.action() + "   /   "
                    + event.result() + "   /   " + duration(event));
        });
        detail.setWrapText(true);
        detail.getStyleClass().add("history-detail");
        status.getStyleClass().add("page-description");
        status.setWrapText(true);
        HBox.setHgrow(status, Priority.ALWAYS);
        status.setMaxWidth(Double.MAX_VALUE);
        older.setOnAction(e -> load(cursor));
        older.setDisable(true);
        HBox footer = new HBox(12, status, older);
        footer.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(table, Priority.ALWAYS);
        session.setEditable(false);
        session.setPromptText("Session messages will appear here.");
        VBox.setVgrow(session, Priority.ALWAYS);
        VBox stored = new VBox(15, filters, table, detail, footer);
        VBox.setVgrow(stored, Priority.ALWAYS);
        stored.visibleProperty().bind(live.selectedProperty().not());
        stored.managedProperty().bind(stored.visibleProperty());
        session.visibleProperty().bind(live.selectedProperty());
        session.managedProperty().bind(session.visibleProperty());
        live.setOnAction(e -> { if (!live.isSelected()) refresh(); });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, new VBox(4, title, subtitle), spacer, live);
        getChildren().addAll(header, stored, session);
    }

    private static String duration(Event e) {
        if (e.action().equals("Connected")) return "—";
        if (e.durationMs() < 1000) return e.durationMs() + " ms";
        var d = Duration.ofMillis(e.durationMs());
        return "%d:%02d:%02d".formatted(d.toHours(), d.toMinutesPart(), d.toSecondsPart());
    }

    private TableColumn<Event, String> column(String title, int width, Function<Event, String> value) {
        TableColumn<Event, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        table.getColumns().add(column);
        return column;
    }

    public void appendLog(String message) {
        session.appendText(TIME.format(Instant.now()) + "  " + message + "\n");
    }

    public void refresh() {
        if (!live.isSelected()) load(Long.MAX_VALUE);
    }

    private void load(long before) {
        if (filters.isDisabled()) return;
        LocalDate date = day.getValue();
        ZoneId zone = ZoneId.systemDefault();
        Query query = before == Long.MAX_VALUE
                ? new Query(client.getText().strip(), category.getValue(),
                    date == null ? 0 : date.atStartOfDay(zone).toInstant().toEpochMilli(),
                    date == null ? HistoryClient.END : date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), before)
                : new Query(page.client(), page.category(), page.from(), page.until(), before);
        filters.setDisable(true);
        older.setDisable(true);
        status.setText("Loading activity…");
        Thread.startVirtualThread(() -> {
            try {
                Event[] events = activityPage(query, HistoryClient::readEvents);
                Platform.runLater(() -> {
                    page = query;
                    showEvents(events, before == Long.MAX_VALUE);
                });
            } catch (IOException | IllegalArgumentException e) {
                Platform.runLater(() -> {
                    filters.setDisable(false);
                    older.setDisable(cursor == Long.MAX_VALUE);
                    table.setPlaceholder(new Label("Could not load activity. Try Refresh."));
                    status.setText("Activity unavailable: " + e.getMessage());
                });
            }
        });
    }

    static Event[] activityPage(Query query, HistoryClient.Reader reader) throws IOException {
        var matches = new java.util.ArrayList<Event>();
        while (matches.size() < 101) {
            Event[] rows = reader.read(query);
            for (Event row : rows) {
                if ("Connection".equals(row.category()) || "Console".equals(row.category())) matches.add(row);
            }
            if (rows.length < 101) break;
            long next = rows[rows.length - 1].id();
            if (next >= query.beforeId()) throw new IOException("Invalid activity cursor");
            query = new Query(query.client(), query.category(), query.from(), query.until(), next);
        }
        return matches.toArray(Event[]::new);
    }

    void showEvents(Event[] events, boolean replace) {
        if (replace) table.getItems().clear();
        table.getItems().addAll(Arrays.asList(events).subList(0, Math.min(events.length, 100)));
        table.setPlaceholder(new Label("No matching activity. Try another date or agent."));
        cursor = events.length > 100 ? events[99].id() : Long.MAX_VALUE;
        older.setDisable(cursor == Long.MAX_VALUE);
        filters.setDisable(false);
        status.setText(table.getItems().size() + " events shown  ·  " + ZoneId.systemDefault());
        if (replace && events.length > 0) table.getSelectionModel().selectFirst();
    }
}
