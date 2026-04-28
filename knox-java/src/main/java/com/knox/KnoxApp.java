package com.knox;

import com.knox.core.Config;
import com.knox.core.KnoxEngine;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.*;
import javafx.stage.Stage;

/**
 * JavaFX Application entry point for KNOX.
 * <p>
 * Phase 1: Simple dark-themed UI with a conversation log, input field,
 * and status bar. Full FXML-based UI comes in Phase 7.
 */
public class KnoxApp extends Application {

    private KnoxEngine engine;
    private VBox conversationLog;
    private ScrollPane scrollPane;
    private TextField inputField;
    private Label statusLabel;

    @Override
    public void start(Stage primaryStage) {
        engine = new KnoxEngine();

        // ── Build UI ─────────────────────────────────────────────
        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: #1a1a2e;");

        // Header
        HBox header = createHeader();
        root.setTop(header);

        // Conversation area
        conversationLog = new VBox(8);
        conversationLog.setPadding(new Insets(16));
        conversationLog.setStyle("-fx-background-color: transparent;");

        scrollPane = new ScrollPane(conversationLog);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle(
            "-fx-background: #1a1a2e; " +
            "-fx-background-color: #1a1a2e; " +
            "-fx-border-color: transparent;"
        );
        // Auto-scroll to bottom
        conversationLog.heightProperty().addListener((obs, old, val) ->
            scrollPane.setVvalue(1.0)
        );
        root.setCenter(scrollPane);

        // Input area
        HBox inputArea = createInputArea();
        root.setBottom(inputArea);

        // ── Wire engine events to UI ─────────────────────────────
        engine.addEventListener(new KnoxEngine.KnoxEventListener() {
            @Override
            public void onResponse(String sender, String message) {
                Platform.runLater(() -> addMessage(sender, message));
            }

            @Override
            public void onShutdown() {
                Platform.runLater(() -> {
                    statusLabel.setText("● Offline");
                    statusLabel.setTextFill(Color.web("#e94560"));
                    // Delay exit so the goodbye message can be spoken
                    new Thread(() -> {
                        try { Thread.sleep(2500); } catch (InterruptedException ignored) {}
                        Platform.exit();
                        System.exit(0);
                    }).start();
                });
            }
        });

        // ── Scene & Stage ────────────────────────────────────────
        Scene scene = new Scene(root, 700, 550);
        primaryStage.setTitle(Config.APP_NAME + " – AI Personal Assistant");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(500);
        primaryStage.setMinHeight(400);
        primaryStage.setOnCloseRequest(e -> {
            engine.shutdown();
            Platform.exit();
            System.exit(0);
        });
        primaryStage.show();

        // ── Start engine ─────────────────────────────────────────
        new Thread(() -> engine.start(), "KNOX-Engine-Init").start();

        // Focus the input field
        inputField.requestFocus();
    }

    // ── UI Builders ──────────────────────────────────────────────

    private HBox createHeader() {
        Label logo = new Label("🤖");
        logo.setStyle("-fx-font-size: 28px;");

        Label title = new Label(Config.APP_NAME);
        title.setStyle(
            "-fx-font-size: 22px; " +
            "-fx-font-weight: bold; " +
            "-fx-text-fill: #e2e2e2;"
        );

        Label subtitle = new Label("AI Personal Assistant");
        subtitle.setStyle(
            "-fx-font-size: 12px; " +
            "-fx-text-fill: #888;"
        );

        VBox titleBox = new VBox(0, title, subtitle);
        titleBox.setAlignment(Pos.CENTER_LEFT);

        statusLabel = new Label("● Online");
        statusLabel.setStyle("-fx-font-size: 12px;");
        statusLabel.setTextFill(Color.web("#4ecca3"));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox header = new HBox(10, logo, titleBox, spacer, statusLabel);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(14, 20, 14, 20));
        header.setStyle(
            "-fx-background-color: #16213e; " +
            "-fx-border-color: #0f3460; " +
            "-fx-border-width: 0 0 1 0;"
        );
        return header;
    }

    private HBox createInputArea() {
        inputField = new TextField();
        inputField.setPromptText("Type a command...");
        inputField.setStyle(
            "-fx-background-color: #16213e; " +
            "-fx-text-fill: #e2e2e2; " +
            "-fx-prompt-text-fill: #666; " +
            "-fx-background-radius: 8; " +
            "-fx-border-radius: 8; " +
            "-fx-border-color: #0f3460; " +
            "-fx-border-width: 1; " +
            "-fx-padding: 10 14; " +
            "-fx-font-size: 14px;"
        );
        HBox.setHgrow(inputField, Priority.ALWAYS);

        Button sendBtn = new Button("▶");
        sendBtn.setStyle(
            "-fx-background-color: #e94560; " +
            "-fx-text-fill: white; " +
            "-fx-font-size: 16px; " +
            "-fx-background-radius: 8; " +
            "-fx-cursor: hand; " +
            "-fx-padding: 8 16;"
        );
        sendBtn.setOnMouseEntered(e ->
            sendBtn.setStyle(sendBtn.getStyle().replace("#e94560", "#ff6b81"))
        );
        sendBtn.setOnMouseExited(e ->
            sendBtn.setStyle(sendBtn.getStyle().replace("#ff6b81", "#e94560"))
        );

        // Send on button click or Enter key
        Runnable sendAction = () -> {
            String text = inputField.getText().trim();
            if (!text.isEmpty()) {
                inputField.clear();
                new Thread(() -> engine.handleInput(text), "KNOX-Input").start();
            }
        };
        sendBtn.setOnAction(e -> sendAction.run());
        inputField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) sendAction.run();
        });

        HBox inputArea = new HBox(10, inputField, sendBtn);
        inputArea.setPadding(new Insets(14, 20, 14, 20));
        inputArea.setAlignment(Pos.CENTER);
        inputArea.setStyle("-fx-background-color: #1a1a2e;");
        return inputArea;
    }

    /**
     * Adds a styled message bubble to the conversation log.
     */
    private void addMessage(String sender, String message) {
        boolean isKnox = sender.equalsIgnoreCase(Config.APP_NAME);

        Label senderLabel = new Label(sender);
        senderLabel.setStyle(
            "-fx-font-size: 11px; " +
            "-fx-font-weight: bold; " +
            "-fx-text-fill: " + (isKnox ? "#4ecca3" : "#e94560") + ";"
        );

        Label msgLabel = new Label(message);
        msgLabel.setWrapText(true);
        msgLabel.setMaxWidth(450);
        msgLabel.setStyle(
            "-fx-font-size: 14px; " +
            "-fx-text-fill: #e2e2e2; " +
            "-fx-padding: 8 14; " +
            "-fx-background-color: " + (isKnox ? "#16213e" : "#0f3460") + "; " +
            "-fx-background-radius: 12;"
        );

        VBox bubble = new VBox(2, senderLabel, msgLabel);
        bubble.setAlignment(isKnox ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
        bubble.setPadding(new Insets(0, isKnox ? 60 : 0, 0, isKnox ? 0 : 60));

        conversationLog.getChildren().add(bubble);
    }

    // ── Main ─────────────────────────────────────────────────────

    public static void main(String[] args) {
        launch(args);
    }
}
