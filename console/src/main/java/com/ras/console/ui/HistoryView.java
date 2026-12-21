package com.ras.console.ui;

import com.ras.common.dto.History.Event;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class HistoryView extends VBox {
    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZONE);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final long WINDOW = Duration.ofDays(30).toMillis();

    private final HistoryClient.Reader reader;
    private final ListView<String> agents = new ListView<>();
    private final ListView<Row> timeline = new ListView<>();
    private final TextField search = new TextField();
    private final Label status = new Label();
    private final Label heading = new Label("Ứng dụng");
    private final Label empty = new Label("Đang tải lịch sử…");
    private final SortedSet<String> known = new TreeSet<>();
    private final List<Event> reports = new ArrayList<>();
    private final Timeline polling = new Timeline(new KeyFrame(javafx.util.Duration.seconds(5), e -> refresh()));
    private long connectionId;
    private long applicationId;
    private boolean loading;
    private LocalDate today = LocalDate.now(ZONE);

    record Row(String date, String time, String app) {}

    public HistoryView() {
        this(HistoryClient::readEvents);
    }

    HistoryView(HistoryClient.Reader reader) {
        super(18);
        this.reader = reader;
        getStyleClass().addAll("workspace-page", "history");
        Label title = new Label("Lịch sử ứng dụng");
        title.getStyleClass().add("page-title");
        status.getStyleClass().add("page-description");
        status.setWrapText(true);
        agents.setId("history-agents");
        agents.setAccessibleText("Máy từng kết nối");
        agents.setPlaceholder(new Label("Chưa có máy"));
        agents.setFixedCellSize(40);
        agents.getSelectionModel().selectedItemProperty().addListener((obs, old, value) -> {
            render();
            timeline.scrollTo(0);
        });
        Label machines = new Label("Máy từng kết nối");
        machines.getStyleClass().add("section-label");
        VBox left = new VBox(12, machines, agents);
        left.getStyleClass().add("history-machines");
        left.setMinWidth(146);
        left.prefWidthProperty().bind(widthProperty().multiply(0.23));
        VBox.setVgrow(agents, Priority.ALWAYS);

        heading.getStyleClass().add("section-title");
        heading.setMinWidth(60);
        search.setId("history-search");
        search.setPromptText("Tìm tên ứng dụng");
        search.setAccessibleText("Tìm tên ứng dụng");
        search.setMinWidth(148);
        search.setPrefWidth(265);
        search.textProperty().addListener((obs, old, value) -> {
            render();
            timeline.scrollTo(0);
        });
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox tools = new HBox(12, heading, gap, search);
        tools.setAlignment(Pos.CENTER_LEFT);
        timeline.setId("application-timeline");
        timeline.setAccessibleText("Giờ ghi nhận và tên ứng dụng");
        timeline.setCellFactory(list -> new HistoryCell());
        empty.setWrapText(true);
        empty.setMaxWidth(320);
        empty.getStyleClass().add("page-description");
        timeline.setPlaceholder(empty);
        VBox.setVgrow(timeline, Priority.ALWAYS);
        VBox right = new VBox(10, tools, timeline);
        right.setMinWidth(0);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox body = new HBox(22, left, right);
        VBox.setVgrow(body, Priority.ALWAYS);
        getChildren().addAll(new VBox(6, title, status), body);
        polling.setCycleCount(Animation.INDEFINITE);
        visibleProperty().addListener((obs, old, visible) -> {
            if (visible) {
                polling.playFromStart();
                refresh();
            } else {
                polling.stop();
            }
        });
        sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) polling.stop();
        });
    }

    public void selectApplications(String agent) {
        search.clear();
        if (known.add(agent)) agents.getItems().setAll(known);
        agents.getSelectionModel().select(agent);
        agents.scrollTo(agent);
    }

    void refresh() {
        if (loading) return;
        loading = true;
        long lastConnection = connectionId;
        long lastReport = applicationId;
        long cutoff = System.currentTimeMillis() - WINDOW;
        Thread.startVirtualThread(() -> {
            try {
                var connections = HistoryClient.since(reader, "Connection", 0, lastConnection);
                var apps = HistoryClient.since(reader, "Application", cutoff, lastReport);
                Platform.runLater(() -> {
                    loading = false;
                    update(connections, apps, Instant.now());
                });
            } catch (IOException | RuntimeException e) {
                Platform.runLater(() -> {
                    loading = false;
                    status.setText("Không thể cập nhật lịch sử. " + e.getMessage());
                    if (reports.isEmpty()) empty.setText("Đang chờ kết nối lại với máy chủ.");
                });
            }
        });
    }

    void update(List<Event> connections, List<Event> apps, Instant now) {
        status.setText("30 ngày gần nhất   ·   Giờ máy chủ nhận báo cáo   ·   Tự cập nhật mỗi 5 giây");
        String selected = agents.getSelectionModel().getSelectedItem();
        LocalDate date = now.atZone(ZONE).toLocalDate();
        boolean changed = !today.equals(date) || !apps.isEmpty();
        today = date;
        for (Event event : connections) {
            connectionId = Math.max(connectionId, event.id());
            known.add(event.client());
        }
        for (Event event : apps) {
            applicationId = Math.max(applicationId, event.id());
            known.add(event.client());
        }
        reports.addAll(apps);
        if (!apps.isEmpty()) {
            reports.sort(Comparator.comparingLong(Event::time).thenComparingLong(Event::id).reversed());
        }
        changed |= reports.removeIf(event -> event.time() < now.toEpochMilli() - WINDOW);
        if (known.size() != agents.getItems().size()) {
            agents.getItems().setAll(known);
            if (selected == null && !reports.isEmpty()) selected = reports.getFirst().client();
            agents.getSelectionModel().select(selected == null ? known.first() : selected);
        }
        if (changed || timeline.getItems().isEmpty()) render();
    }

    private void render() {
        String agent = agents.getSelectionModel().getSelectedItem();
        heading.setText(agent == null ? "Ứng dụng" : agent);
        String needle = search.getText().strip().toLowerCase(Locale.ROOT);
        List<Row> rows = new ArrayList<>();
        LocalDate previous = null;
        for (Event event : reports) {
            if (!event.client().equals(agent) || !event.action().toLowerCase(Locale.ROOT).contains(needle)) continue;
            Instant time = Instant.ofEpochMilli(event.time());
            LocalDate date = time.atZone(ZONE).toLocalDate();
            if (!date.equals(previous)) {
                String prefix = date.equals(today) ? "Hôm nay  ·  " :
                        date.equals(today.minusDays(1)) ? "Hôm qua  ·  " : "";
                rows.add(new Row(prefix + DATE.format(date), null, null));
                previous = date;
            }
            rows.add(new Row(null, TIME.format(time), event.action()));
        }
        if (!timeline.getItems().equals(rows)) timeline.getItems().setAll(rows);
        if (agent == null) empty.setText("Chưa có máy nào trong lịch sử.");
        else if (!needle.isEmpty()) empty.setText("Không tìm thấy ứng dụng phù hợp.");
        else empty.setText(agent + " chưa chia sẻ báo cáo ứng dụng trong 30 ngày qua.");
    }

    private static final class HistoryCell extends ListCell<Row> {
        private final Label time = new Label();
        private final Label app = new Label();
        private final HBox line = new HBox(18, time, app);

        HistoryCell() {
            time.setMinWidth(78);
            time.getStyleClass().add("report-time");
            app.getStyleClass().add("report-app");
            line.setAlignment(Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(Row item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(null);
            setText(null);
            setAccessibleText(null);
            getStyleClass().remove("report-day");
            if (empty || item == null) return;
            if (item.date() != null) {
                getStyleClass().add("report-day");
                setText(item.date());
            } else {
                time.setText(item.time());
                app.setText(item.app());
                setAccessibleText(item.time() + " " + item.app());
                setGraphic(line);
            }
        }
    }
}
