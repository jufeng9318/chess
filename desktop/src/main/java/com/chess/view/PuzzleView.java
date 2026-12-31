package com.chess.view;

import com.chess.ai.Difficulty;
import com.chess.controller.GameController;
import com.chess.game.GameState;
import com.chess.game.puzzle.Puzzle;
import com.chess.game.puzzle.PuzzleLibrary;
import com.chess.model.Move;
import com.chess.store.PuzzleProgressStore;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;

import java.util.List;

/**
 * 桌面端残局闯关界面：关卡列表（按难度分组、显示最佳星级）、步数/提示/重来/返回、星级结算与进度持久化。
 */
public class PuzzleView {

    private static final double BOARD_WIDTH = 560;
    private static final double BOARD_HEIGHT = 620;

    private Stage stage;
    private BoardCanvas boardCanvas;
    private GameController controller;
    private PuzzleLibrary library;
    private PuzzleProgressStore progress;
    private Puzzle currentPuzzle;

    private VBox listBox;
    private Label titleLabel;
    private Label sourceLabel;
    private Label stepLabel;
    private Label hintLabel;
    private Label statusLabel;
    private Button hintBtn;
    private Button restartBtn;
    private Button backBtn;

    public void show() {
        library = PuzzleLibrary.loadDefault();
        progress = new PuzzleProgressStore();

        stage = new Stage();
        stage.setTitle("残局闯关");
        stage.setResizable(false);

        boardCanvas = new BoardCanvas(BOARD_WIDTH, BOARD_HEIGHT);
        controller = new GameController(boardCanvas, Difficulty.MEDIUM);
        boardCanvas.setOnMouseClicked(e -> {
            int row = boardCanvas.toRow(e.getY());
            int col = boardCanvas.toCol(e.getX());
            if (row >= 0 && row < 10 && col >= 0 && col < 9) {
                controller.onCellClick(row, col);
            }
        });

        controller.setStatusListener(status -> Platform.runLater(() -> {
            if (statusLabel != null) statusLabel.setText(status);
        }));
        controller.setBoardChangeListener(() -> Platform.runLater(this::updatePuzzleInfo));
        controller.setGameOverListener(message -> Platform.runLater(() -> {
            onGameOver(message);
        }));

        // === 左侧关卡列表 ===
        listBox = new VBox(4);
        listBox.setPadding(new Insets(8));
        ScrollPane scroll = new ScrollPane(listBox);
        scroll.setFitToWidth(true);
        scroll.setPrefWidth(280);
        scroll.setPrefHeight(BOARD_HEIGHT);
        scroll.setStyle("-fx-background: #F5DEB3; -fx-border-color: #8B4513;");

        VBox leftPanel = new VBox(6, new Label("关卡列表"), scroll);
        leftPanel.setPadding(new Insets(8));
        leftPanel.setPrefWidth(300);
        leftPanel.setStyle("-fx-background-color: #F5DEB3; -fx-border-color: #8B4513; -fx-border-width: 0 0 0 1;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // === 右侧棋盘与工具栏 ===
        titleLabel = new Label("请选择关卡");
        titleLabel.setFont(Font.font("KaiTi", FontWeight.BOLD, 17));
        sourceLabel = new Label("");
        sourceLabel.setStyle("-fx-text-fill: #6b4a2a;");
        stepLabel = new Label("步数: -");
        hintLabel = new Label("提示: 0 次");
        statusLabel = new Label("");
        statusLabel.setStyle("-fx-text-fill: #5C3A1E; -fx-font-style: italic;");

        hintBtn = new Button("提示");
        hintBtn.setOnAction(e -> requestHint());
        restartBtn = new Button("重来");
        restartBtn.setOnAction(e -> restartPuzzle());
        backBtn = new Button("返回");
        backBtn.setOnAction(e -> close());

        HBox buttonRow = new HBox(8, hintBtn, restartBtn, backBtn);
        buttonRow.setAlignment(Pos.CENTER_LEFT);

        VBox topBar = new VBox(4,
                new HBox(10, titleLabel, sourceLabel),
                new HBox(12, stepLabel, hintLabel, statusLabel),
                buttonRow);
        topBar.setPadding(new Insets(8, 12, 8, 12));
        topBar.setStyle("-fx-background-color: #F5DEB3; -fx-border-color: #8B4513; -fx-border-width: 0 0 1 0;");

        BorderPane rightPanel = new BorderPane();
        rightPanel.setTop(topBar);
        rightPanel.setCenter(boardCanvas);
        rightPanel.setStyle("-fx-background-color: #F5DEB3;");

        BorderPane root = new BorderPane();
        root.setLeft(leftPanel);
        root.setCenter(rightPanel);
        root.setStyle("-fx-background-color: #F5DEB3;");

        Scene scene = new Scene(root);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> controller.shutdown());
        stage.show();

        refreshPuzzleList();
        List<Puzzle> all = library.getAll();
        if (!all.isEmpty()) {
            startPuzzle(all.get(0));
        }
    }

    private void refreshPuzzleList() {
        listBox.getChildren().clear();
        String[] diffOrder = {"EASY", "MEDIUM", "HARD"};
        String[] diffNames = {"简单", "普通", "困难"};
        for (int i = 0; i < diffOrder.length; i++) {
            Difficulty d = Difficulty.valueOf(diffOrder[i]);
            List<Puzzle> group = library.byDifficulty(d);
            if (group.isEmpty()) continue;
            Label header = new Label(diffNames[i] + "（" + group.size() + "）");
            header.setFont(Font.font("KaiTi", FontWeight.BOLD, 14));
            header.setStyle("-fx-text-fill: #5C3A1E; -fx-padding: 4 0 2 0;");
            listBox.getChildren().add(header);
            for (Puzzle p : group) {
                Button btn = new Button(buttonText(p));
                btn.setMaxWidth(Double.MAX_VALUE);
                btn.setAlignment(Pos.CENTER_LEFT);
                if (currentPuzzle != null && currentPuzzle.id.equals(p.id)) {
                    btn.setStyle("-fx-background-color: #C4954A; -fx-text-fill: #FFF5E0;");
                }
                btn.setOnAction(e -> startPuzzle(p));
                listBox.getChildren().add(btn);
            }
        }
    }

    private String buttonText(Puzzle p) {
        int stars = progress.getStars(p.id);
        String starText = stars == 0 ? "未通关" : "★".repeat(stars) + "☆".repeat(3 - stars);
        return p.id + "  " + p.title + "  " + starText;
    }

    private void startPuzzle(Puzzle p) {
        currentPuzzle = p;
        titleLabel.setText(p.id + " " + p.title);
        sourceLabel.setText(p.source.isEmpty() ? "" : "出处: " + p.source);
        hintLabel.setText("提示: 0 次");
        statusLabel.setText("");
        boardCanvas.setHintMove(null);
        controller.startPuzzle(p, Difficulty.MEDIUM);
        updatePuzzleInfo();
        refreshPuzzleList();
    }

    private void restartPuzzle() {
        if (currentPuzzle == null) return;
        boardCanvas.setHintMove(null);
        controller.restart(Difficulty.MEDIUM);
        updatePuzzleInfo();
    }

    private void requestHint() {
        if (currentPuzzle == null) return;
        if (controller.getState() != GameState.PLAYER_TURN) return;
        Move move = controller.requestHint();
        if (move == null) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION, "当前无法给出提示");
            alert.setHeaderText(null);
            alert.showAndWait();
            return;
        }
        boardCanvas.setHintMove(move);
        updatePuzzleInfo();
    }

    private void updatePuzzleInfo() {
        if (currentPuzzle == null || controller == null) return;
        var session = controller.getSession();
        stepLabel.setText("步数: " + session.getPlayerMoveCount() + " / " + session.getPlayerMoveLimit());
        String hintText = "提示: " + session.getHintCount() + " 次";
        if (session.isPuzzleSolved()) {
            hintText += "  星级: " + "★".repeat(session.getStars()) + "☆".repeat(3 - session.getStars());
        }
        hintLabel.setText(hintText);
        hintBtn.setDisable(controller.getState() != GameState.PLAYER_TURN);
    }

    private void onGameOver(String message) {
        if (currentPuzzle == null) return;
        var session = controller.getSession();
        if (session.isPuzzleMode() && session.isPuzzleSolved()) {
            progress.recordResult(currentPuzzle.id, session.getStars(), session.getHintCount());
            progress.save();
        }
        updatePuzzleInfo();
        refreshPuzzleList();
    }

    private void close() {
        if (controller != null) controller.shutdown();
        if (stage != null) stage.close();
    }
}
