package com.ras.console.ui;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;

public class CyberpunkTheme {

    // Modern Enterprise SOC Slate Palette
    public static final String COLOR_BG_ROOT = "#0f172a";       // Slate 900
    public static final String COLOR_BG_SURFACE = "#1e293b";    // Slate 800
    public static final String COLOR_BG_ELEVATED = "#334155";   // Slate 700
    public static final String COLOR_BORDER = "#334155";        // Slate 700
    public static final String COLOR_BORDER_SUBTLE = "rgba(255, 255, 255, 0.08)";

    public static final String COLOR_PRIMARY_CYAN = "#38bdf8";    // Sky 400
    public static final String COLOR_SECONDARY_INDIGO = "#818cf8"; // Indigo 400
    public static final String COLOR_STATUS_ONLINE = "#10b981";   // Emerald 500
    public static final String COLOR_STATUS_WARNING = "#f59e0b";  // Amber 500
    public static final String COLOR_STATUS_DANGER = "#ef4444";   // Red 500

    public static final String COLOR_TEXT_MAIN = "#f8fafc";       // Slate 50
    public static final String COLOR_TEXT_MUTED = "#94a3b8";      // Slate 400
    public static final String COLOR_TEXT_DISABLED = "#6b7280";   // Gray 500

    public static final String FONT_MONO = "'Consolas'";
    public static final String FONT_SANS = "'Segoe UI'";

    public static void applyTheme(Scene scene) {
        scene.getStylesheets().add(java.util.Objects.requireNonNull(
                CyberpunkTheme.class.getResource("/styles/console.css")).toExternalForm());
    }

    public static VBox createCardContainer(String title) {
        VBox card = new VBox(14);
        card.setPadding(new Insets(20));
        card.setStyle("""
            -fx-background-color: #1e293b;
            -fx-border-color: #334155;
            -fx-border-radius: 8px;
            -fx-background-radius: 8px;
            """);
        if (title != null && !title.isBlank()) {
            Label header = new Label(title.toUpperCase());
            header.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 12px; -fx-letter-spacing: 1px; -fx-font-family: 'JetBrains Mono', monospace;");
            card.getChildren().add(header);
        }
        return card;
    }
}
