package com.ras.console.ui;

import javafx.scene.control.Hyperlink;
import javafx.scene.control.TableCell;

import java.util.function.Consumer;

final class AgentLinkCell<T> extends TableCell<T, String> {
    private final Hyperlink link = new Hyperlink();

    AgentLinkCell(Consumer<String> open) {
        link.getStyleClass().add("agent-link");
        link.setOnAction(event -> open.accept(getItem()));
    }

    @Override
    protected void updateItem(String name, boolean empty) {
        super.updateItem(name, empty);
        boolean clickable = !empty && name != null && !name.isBlank()
                && !name.equals("ALL") && !name.equals("UNKNOWN") && !name.equals("N/A");
        setText(empty || clickable ? null : name);
        link.setText(name);
        link.setAccessibleText("Application history for " + name);
        setGraphic(clickable ? link : null);
    }
}
