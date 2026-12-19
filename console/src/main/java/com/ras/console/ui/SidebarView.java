package com.ras.console.ui;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public class SidebarView extends VBox {
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    private final Map<String, Button> navButtons = new HashMap<>();
    private final Consumer<String> onNavSelected;

    public SidebarView(Consumer<String> onNavSelected) {
        this.onNavSelected = onNavSelected;
        getStyleClass().add("sidebar");
        setMinWidth(190);
        setPrefWidth(190);
        setMaxWidth(190);
        setSpacing(6);
        Label section = new Label("WORKSPACE");
        section.getStyleClass().add("nav-heading");
        getChildren().add(section);
        addNavButton("DASHBOARD", "Overview");
        addNavButton("CLIENTS", "Agents");
        addNavButton("PROCESSES", "Processes");
        addNavButton("FILES", "File explorer");
        addNavButton("SCREEN", "Screen stream");
        addNavButton("TERMINAL", "Terminal");
        addNavButton("AUDIT", "Activity log");
        addNavButton("HISTORY", "History");
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label footer = new Label("Remote Administration\nv1.0-SNAPSHOT");
        footer.getStyleClass().add("sidebar-footer");
        getChildren().addAll(spacer, footer);
        // Mark the initial tab without fetching before application startup is complete.
        navButtons.get("DASHBOARD").pseudoClassStateChanged(ACTIVE, true);
    }

    private void addNavButton(String key, String text) {
        Button button = new Button(text);
        button.getStyleClass().add("nav-button");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setOnAction(event -> setActiveNav(key));
        navButtons.put(key, button);
        getChildren().add(button);
    }

    public void setActiveNav(String key) {
        if (!navButtons.containsKey(key)) return;
        navButtons.forEach((name, button) -> {
            button.pseudoClassStateChanged(ACTIVE, name.equals(key));
            button.setAccessibleHelp(name.equals(key) ? "Current page" : "Open " + button.getText());
        });
        if (onNavSelected != null) onNavSelected.accept(key);
    }
}
