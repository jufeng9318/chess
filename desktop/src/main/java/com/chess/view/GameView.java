package com.chess.view;

import com.chess.ai.Difficulty;
import com.chess.game.PlyAnalysis;
import com.chess.game.PuzzleHint;
import com.chess.game.puzzle.Puzzle;
import com.chess.game.puzzle.PuzzleLibrary;
import com.chess.analysis.RecordAnalyzer;
import com.chess.controller.GameController;
import com.chess.engine.ElephantEyeEngine;
import com.chess.engine.EngineSettings;
import com.chess.game.GameRecord;
import com.chess.game.GameState;
import com.chess.game.MoveRecord;
import com.chess.store.PuzzleProgressStore;
import com.chess.store.RecordStore;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

public class GameView {

    private static final double BOARD_WIDTH = 560;
    private static final double BOARD_HEIGHT = 620;

    private Stage stage;
    private BoardCanvas boardCanvas;
    private GameController controller;
    private Label statusLabel;
    private Label reviewInfo;
    private Label analysisProgress;
    private Label evalLabel;
    private ProgressBar evalBar;
    private ListView<MoveItem> moveList;
    private Button undoBtn;
    private Button resignBtn;
    private Button drawBtn;
    private Button returnBtn;
    private Button analyzeBtn;
    private Button cancelAnalyzeBtn;
    private ComboBox<Difficulty> difficultyBox;

    // === 残局闯关 ===
    private HBox actionRow;
    private VBox puzzleBar;
    private VBox puzzlePanel;
    private VBox puzzleListBox;
    private Label puzzleInfoLabel;
    private Label puzzleMovesLabel;
    private Label puzzleHintLabel;
    private Button hintBtn;
    private Button puzzleRestartBtn;
    private Button puzzleBackBtn;
    private boolean puzzleMode = false;
    private Puzzle currentPuzzle;
    private PuzzleLibrary puzzleLibrary;
    private final Map<String, PuzzleProgressStore.Progress> puzzleProgress = new HashMap<>();

    private boolean reviewing = false;
    private int reviewPly = 0;
    private GameRecord reviewRecord;
    private boolean suppressSelection = false;
    private final Map<Integer, PlyAnalysis> analysisMap = new HashMap<>();
    private Thread analysisThread;
    private AtomicBoolean analysisCancel;

    public void show() {
        stage = new Stage();
        stage.setTitle("中国象棋");
        stage.setResizable(false);

        loadPuzzleLibrary();
        puzzleProgress.putAll(PuzzleProgressStore.load());

        boardCanvas = new BoardCanvas(BOARD_WIDTH, BOARD_HEIGHT);
        Difficulty defaultDifficulty = Difficulty.MEDIUM;
        controller = new GameController(boardCanvas, defaultDifficulty);
        controller.setCustomGameOver(true);

        boardCanvas.setOnMouseClicked(e -> {
            if (reviewing) return;
            int row = boardCanvas.toRow(e.getY());
            int col = boardCanvas.toCol(e.getX());
            if (row >= 0 && row < 10 && col >= 0 && col < 9) {
                controller.onCellClick(row, col);
            }
        });

        // === 顶部工具栏 ===
        difficultyBox = new ComboBox<>();
        difficultyBox.getItems().addAll(Difficulty.values());
        difficultyBox.setValue(defaultDifficulty);
        difficultyBox.setMinWidth(110);

        Button newGameBtn = new Button("新游戏");
        newGameBtn.setMinWidth(76);
        newGameBtn.setOnAction(e -> startNewGame());

        Button puzzleModeBtn = new Button("残局闯关");
        puzzleModeBtn.setMinWidth(80);
        puzzleModeBtn.setOnAction(e -> enterPuzzleMode());

        undoBtn = new Button("悔棋");
        undoBtn.setMinWidth(76);
        undoBtn.setOnAction(e -> {
            if (reviewing) return;
            controller.undoMove();
        });

        resignBtn = new Button("认输");
        resignBtn.setMinWidth(64);
        resignBtn.setOnAction(e -> {
            if (reviewing || controller.getState() != GameState.PLAYER_TURN) return;
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定认输吗？", ButtonType.YES, ButtonType.NO);
            confirm.setTitle("认输");
            confirm.setHeaderText(null);
            confirm.showAndWait().ifPresent(type -> {
                if (type == ButtonType.YES) controller.resign();
            });
        });

        drawBtn = new Button("和棋");
        drawBtn.setMinWidth(64);
        drawBtn.setOnAction(e -> {
            if (reviewing || controller.getState() != GameState.PLAYER_TURN) return;
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定和棋吗？", ButtonType.YES, ButtonType.NO);
            confirm.setTitle("和棋");
            confirm.setHeaderText(null);
            confirm.showAndWait().ifPresent(type -> {
                if (type == ButtonType.YES) controller.agreeDraw();
            });
        });

        Button saveBtn = new Button("保存棋谱");
        saveBtn.setOnAction(e -> saveRecord());
        Button openBtn = new Button("打开棋谱");
        openBtn.setOnAction(e -> openRecord());
        Button importFenBtn = new Button("导入FEN");
        importFenBtn.setOnAction(e -> importFen());
        Button exportFenBtn = new Button("导出FEN");
        exportFenBtn.setOnAction(e -> exportFen());
        Button settingsBtn = new Button("引擎设置");
        settingsBtn.setOnAction(e -> showEngineSettings());

        actionRow = new HBox(8);
        actionRow.setAlignment(Pos.CENTER_LEFT);
        actionRow.getChildren().addAll(
                new Label("难度:"), difficultyBox, newGameBtn, puzzleModeBtn, undoBtn, resignBtn, drawBtn,
                new Separator(), saveBtn, openBtn, importFenBtn, exportFenBtn, settingsBtn
        );

        Label turnLabel = new Label("执红先行");
        turnLabel.setFont(Font.font("KaiTi", FontWeight.BOLD, 15));
        turnLabel.setTextFill(Color.web("#8B0000"));

        statusLabel = new Label("红方回合");
        statusLabel.setFont(Font.font("KaiTi", FontPosture.ITALIC, 13));
        statusLabel.setTextFill(Color.web("#5C3A1E"));

        HBox statusRow = new HBox(10);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        statusRow.getChildren().addAll(turnLabel, new Separator(), statusLabel);

        puzzleBar = buildPuzzleBar();

        VBox toolbar = new VBox(6, actionRow, puzzleBar, statusRow);
        toolbar.setPadding(new Insets(8, 14, 8, 14));
        toolbar.setStyle(
                "-fx-background-color: #F5DEB3;" +
                "-fx-border-color: #8B4513;" +
                "-fx-border-width: 0 0 1 0;"
        );

        // === 右侧棋谱/复盘/分析面板 ===
        VBox panel = buildSidePanel();
        puzzlePanel = buildPuzzlePanel();

        BorderPane root = new BorderPane();
        root.setTop(toolbar);
        root.setCenter(boardCanvas);
        root.setRight(panel);
        root.setLeft(puzzlePanel);
        root.setStyle("-fx-background-color: #F5DEB3;");

        Scene scene = new Scene(root);
        stage.setScene(scene);
        stage.show();

        // 监听器
        controller.setStatusListener(status -> Platform.runLater(() -> {
            if (!reviewing) statusLabel.setText(status);
        }));
        controller.setBoardChangeListener(() -> {
            if (reviewing) return;
            if (puzzleMode) {
                boardCanvas.clearHint();
                puzzleHintLabel.setText("");
                updatePuzzleLabels();
                refreshMoveList();
                updateActionStates();
                return;
            }
            GameRecord rec = controller.exportRecord();
            RecordStore.saveRecent(rec);
            refreshMoveList();
            updateActionStates();
        });
        controller.setGameOverListener(message -> {
            if (puzzleMode) {
                handlePuzzleGameOver(message);
                return;
            }
            GameRecord rec = controller.exportRecord();
            RecordStore.saveRecent(rec);
            Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
            alert.setTitle("游戏结束");
            alert.setHeaderText(null);
            alert.showAndWait();
            reviewRecord = rec;
            reviewing = true;
            reviewPly = rec.moves.size();
            boardCanvas.setBoard(rec.boardAtPly(reviewPly));
            boardCanvas.clearSelection();
            refreshMoveList();
            updateReviewUi();
        });

        stage.setOnCloseRequest(e -> {
            cancelAnalysis();
            controller.shutdown();
            Platform.exit();
        });

        // 启动时恢复最近一局
        loadRecentOnStartup();
        refreshMoveList();
        refreshPuzzleList();
        updateReviewUi();
    }

    // === 残局闯关 ===

    private void loadPuzzleLibrary() {
        try (InputStream in = getClass().getResourceAsStream("/puzzles/classic.txt")) {
            if (in == null) {
                System.err.println("[Puzzle] 未找到 /puzzles/classic.txt");
                return;
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            puzzleLibrary = PuzzleLibrary.fromText(text);
        } catch (Exception ex) {
            System.err.println("[Puzzle] 关卡库加载失败: " + ex.getMessage());
        }
    }

    private VBox buildPuzzleBar() {
        puzzleInfoLabel = new Label("请选择关卡");
        puzzleInfoLabel.setFont(Font.font("KaiTi", FontWeight.BOLD, 14));
        puzzleInfoLabel.setTextFill(Color.web("#8B0000"));
        puzzleMovesLabel = new Label("");
        puzzleMovesLabel.setFont(Font.font("KaiTi", FontPosture.ITALIC, 13));
        puzzleMovesLabel.setTextFill(Color.web("#5C3A1E"));
        hintBtn = new Button("提示");
        hintBtn.setOnAction(e -> requestPuzzleHint());
        puzzleRestartBtn = new Button("重来");
        puzzleRestartBtn.setOnAction(e -> {
            if (currentPuzzle != null) startPuzzle(currentPuzzle);
        });
        puzzleBackBtn = new Button("返回对局");
        puzzleBackBtn.setOnAction(e -> exitPuzzleMode());

        HBox row = new HBox(8, puzzleInfoLabel, new Separator(), puzzleMovesLabel,
                hintBtn, puzzleRestartBtn, puzzleBackBtn);
        row.setAlignment(Pos.CENTER_LEFT);

        puzzleHintLabel = new Label("");
        puzzleHintLabel.setFont(Font.font("KaiTi", FontPosture.ITALIC, 13));
        puzzleHintLabel.setTextFill(Color.web("#005A9E"));
        puzzleHintLabel.setWrapText(true);

        VBox bar = new VBox(4, row, puzzleHintLabel);
        bar.setVisible(false);
        bar.setManaged(false);
        return bar;
    }

    private VBox buildPuzzlePanel() {
        Label title = new Label("残局闯关");
        title.setFont(Font.font("KaiTi", FontWeight.BOLD, 15));
        Label tip = new Label("选择关卡开始挑战");
        tip.setFont(Font.font("KaiTi", FontPosture.ITALIC, 12));
        tip.setTextFill(Color.web("#5C3A1E"));

        puzzleListBox = new VBox(4);
        puzzleListBox.setPadding(new Insets(4));
        ScrollPane scroll = new ScrollPane(puzzleListBox);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(520);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox panel = new VBox(8, title, tip, scroll);
        panel.setPadding(new Insets(8, 10, 8, 10));
        panel.setPrefWidth(250);
        panel.setStyle("-fx-background-color: #F5DEB3; -fx-border-color: #8B4513; -fx-border-width: 0 1 0 0;");
        panel.setVisible(false);
        panel.setManaged(false);
        return panel;
    }

    private static String starsText(int stars) {
        int filled = Math.max(0, Math.min(3, stars));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) sb.append(i < filled ? "★" : "☆");
        return sb.toString();
    }

    private void refreshPuzzleList() {
        if (puzzleListBox == null) return;
        puzzleListBox.getChildren().clear();
        if (puzzleLibrary == null) {
            puzzleListBox.getChildren().add(new Label("关卡库加载失败"));
            return;
        }
        Difficulty[] order = {Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD};
        String[] names = {"简单", "普通", "困难"};
        for (int i = 0; i < order.length; i++) {
            List<Puzzle> list = puzzleLibrary.byDifficulty(order[i]);
            if (list.isEmpty()) continue;
            Label header = new Label(names[i] + "（" + list.size() + "）");
            header.setFont(Font.font("KaiTi", FontWeight.BOLD, 13));
            header.setTextFill(Color.web("#8B0000"));
            header.setPadding(new Insets(6, 0, 2, 2));
            puzzleListBox.getChildren().add(header);
            for (Puzzle p : list) {
                PuzzleProgressStore.Progress prog = puzzleProgress.get(p.id);
                int stars = prog == null ? 0 : prog.stars;
                String text = p.id + " " + p.title + "  " + starsText(stars)
                        + (prog == null ? " 未通关" : "") + " · 限" + p.moveLimit + "步"
                        + (p.player == com.chess.model.Color.BLACK ? " · 执黑" : "");
                Button btn = new Button(text);
                btn.setMaxWidth(Double.MAX_VALUE);
                btn.setAlignment(Pos.CENTER_LEFT);
                if (currentPuzzle != null && currentPuzzle.id.equals(p.id)) {
                    btn.setStyle("-fx-base: #E8C98A; -fx-font-weight: bold;");
                }
                btn.setOnAction(e -> startPuzzle(p));
                puzzleListBox.getChildren().add(btn);
            }
        }
    }

    private void enterPuzzleMode() {
        cancelAnalysis();
        puzzleMode = true;
        reviewing = false;
        reviewPly = 0;
        reviewRecord = null;
        analysisMap.clear();
        currentPuzzle = null;
        boardCanvas.clearHint();
        actionRow.setVisible(false);
        actionRow.setManaged(false);
        puzzleBar.setVisible(true);
        puzzleBar.setManaged(true);
        puzzlePanel.setVisible(true);
        puzzlePanel.setManaged(true);
        puzzleInfoLabel.setText("请选择关卡");
        puzzleMovesLabel.setText("");
        puzzleHintLabel.setText("");
        hintBtn.setDisable(true);
        puzzleRestartBtn.setDisable(true);
        refreshPuzzleList();
        refreshMoveList();
        updateReviewUi();
        statusLabel.setText("请选择残局关卡");
    }

    private void exitPuzzleMode() {
        puzzleMode = false;
        currentPuzzle = null;
        boardCanvas.clearHint();
        actionRow.setVisible(true);
        actionRow.setManaged(true);
        puzzleBar.setVisible(false);
        puzzleBar.setManaged(false);
        puzzlePanel.setVisible(false);
        puzzlePanel.setManaged(false);
        startNewGame();
    }

    private void startPuzzle(Puzzle p) {
        cancelAnalysis();
        currentPuzzle = p;
        reviewing = false;
        reviewPly = 0;
        reviewRecord = null;
        analysisMap.clear();
        boardCanvas.clearHint();
        puzzleHintLabel.setText("");
        controller.startPuzzle(p);
        updatePuzzleLabels();
        refreshMoveList();
        refreshPuzzleList();
        updateReviewUi();
    }

    private void updatePuzzleLabels() {
        if (!puzzleMode || currentPuzzle == null) return;
        com.chess.game.GameSession s = controller.getSession();
        puzzleInfoLabel.setText("关卡 " + currentPuzzle.id + " " + currentPuzzle.title
                + (currentPuzzle.source == null || currentPuzzle.source.isEmpty() ? "" : " · " + currentPuzzle.source)
                + " · " + (currentPuzzle.player == com.chess.model.Color.RED ? "执红" : "执黑"));
        puzzleMovesLabel.setText("步数 " + s.getPlayerMoveCount() + "/" + currentPuzzle.moveLimit
                + " · 提示 " + s.getHintCount() + " 次");
    }

    private void requestPuzzleHint() {
        if (!puzzleMode || currentPuzzle == null) return;
        PuzzleHint hint = controller.getSession().requestHint();
        if (hint == null) {
            puzzleHintLabel.setText("当前无法提示（请等待轮到你走子）");
            return;
        }
        boardCanvas.setHint(hint.fromRow, hint.fromCol, hint.toRow, hint.toCol);
        updatePuzzleLabels();
        updateActionStates();
        puzzleHintLabel.setText("提示：" + (hint.fromSolution ? "按解法走 " : "引擎推荐 ")
                + "(" + hint.fromRow + "," + hint.fromCol + ") → (" + hint.toRow + "," + hint.toCol + ")"
                + (currentPuzzle.hint == null || currentPuzzle.hint.isEmpty() ? "" : "  " + currentPuzzle.hint));
    }

    private void handlePuzzleGameOver(String message) {
        com.chess.game.GameSession s = controller.getSession();
        boolean playerRed = s.getPlayerColor() == com.chess.model.Color.RED;
        boolean win = playerRed
                ? GameRecord.RESULT_RED_WIN.equals(s.getResult())
                : GameRecord.RESULT_BLACK_WIN.equals(s.getResult());
        if (win && currentPuzzle != null) {
            int hints = s.getHintCount();
            int stars = hints == 0 ? 3 : (hints == 1 ? 2 : 1);
            PuzzleProgressStore.record(puzzleProgress, currentPuzzle.id, stars, hints);
            PuzzleProgressStore.save(puzzleProgress);
            refreshPuzzleList();
            info("闯关成功", "恭喜！闯关成功！\n\n关卡：" + currentPuzzle.id + " " + currentPuzzle.title
                    + "\n使用步数：" + s.getPlayerMoveCount() + "/" + currentPuzzle.moveLimit
                    + "\n使用提示：" + hints + " 次\n获得星级：" + starsText(stars));
        } else {
            info("闯关失败", message + "\n\n可以点击“重来”再试一次。");
        }
        updatePuzzleLabels();
        updateActionStates();
    }

    private VBox buildSidePanel() {
        Label listTitle = new Label("着法列表");
        listTitle.setFont(Font.font("KaiTi", FontWeight.BOLD, 15));

        moveList = new ListView<>();
        moveList.setPrefWidth(280);
        moveList.setPrefHeight(420);
        VBox.setVgrow(moveList, Priority.ALWAYS);
        moveList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(MoveItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(item.display());
                if (item.analysis != null && "BLUNDER".equals(item.analysis.classification)) {
                    setStyle("-fx-text-fill: #B00020; -fx-font-weight: bold;");
                } else if (item.analysis != null && "MISTAKE".equals(item.analysis.classification)) {
                    setStyle("-fx-text-fill: #C77700;");
                } else {
                    setStyle("");
                }
            }
        });
        moveList.getSelectionModel().selectedIndexProperty().addListener((obs, old, idx) -> {
            if (suppressSelection || idx == null || idx.intValue() < 0) return;
            jumpToPly(idx.intValue() + 1);
        });

        Button firstBtn = new Button("|<");
        firstBtn.setTooltip(new Tooltip("首步"));
        firstBtn.setOnAction(e -> jumpToPly(0));
        Button prevBtn = new Button("<");
        prevBtn.setTooltip(new Tooltip("上一步"));
        prevBtn.setOnAction(e -> jumpToPly(reviewing ? reviewPly - 1 : Math.max(0, controller.getSession().getMoveHistory().size() - 1)));
        Button nextBtn = new Button(">");
        nextBtn.setTooltip(new Tooltip("下一步"));
        nextBtn.setOnAction(e -> jumpToPly((reviewing ? reviewPly : controller.getSession().getMoveHistory().size()) + 1));
        Button lastBtn = new Button(">|");
        lastBtn.setTooltip(new Tooltip("末步"));
        lastBtn.setOnAction(e -> {
            int total = reviewing && reviewRecord != null
                    ? reviewRecord.moves.size()
                    : controller.getSession().getMoveHistory().size();
            jumpToPly(total);
        });

        HBox navRow = new HBox(6, firstBtn, prevBtn, nextBtn, lastBtn);
        navRow.setAlignment(Pos.CENTER_LEFT);

        returnBtn = new Button("返回对局");
        returnBtn.setOnAction(e -> exitReview());
        reviewInfo = new Label("");
        HBox reviewRow = new HBox(8, returnBtn, reviewInfo);
        reviewRow.setAlignment(Pos.CENTER_LEFT);

        Separator sep = new Separator();

        Label analysisTitle = new Label("AI 分析");
        analysisTitle.setFont(Font.font("KaiTi", FontWeight.BOLD, 15));
        analyzeBtn = new Button("开始分析");
        analyzeBtn.setOnAction(e -> startAnalysis());
        cancelAnalyzeBtn = new Button("取消");
        cancelAnalyzeBtn.setDisable(true);
        cancelAnalyzeBtn.setOnAction(e -> cancelAnalysis());
        HBox analysisBtns = new HBox(8, analyzeBtn, cancelAnalyzeBtn);

        evalBar = new ProgressBar(0.5);
        evalBar.setPrefWidth(250);
        evalLabel = new Label("评估: -");
        analysisProgress = new Label("未分析");

        VBox panel = new VBox(8,
                listTitle, moveList, navRow, reviewRow,
                sep, analysisTitle, analysisBtns, evalBar, evalLabel, analysisProgress);
        panel.setPadding(new Insets(8, 10, 8, 10));
        panel.setPrefWidth(300);
        panel.setStyle("-fx-background-color: #F5DEB3; -fx-border-color: #8B4513; -fx-border-width: 0 0 0 1;");
        return panel;
    }

    // === 对局/复盘状态 ===

    private void startNewGame() {
        cancelAnalysis();
        reviewing = false;
        reviewPly = 0;
        reviewRecord = null;
        analysisMap.clear();
        Difficulty selected = difficultyBox.getValue();
        controller.restart(selected);
        RecordStore.saveRecent(controller.exportRecord());
        refreshMoveList();
        updateReviewUi();
        statusLabel.setText("红方回合");
    }

    private void loadRecentOnStartup() {
        GameRecord recent = RecordStore.loadRecent();
        if (recent == null || recent.moves.isEmpty()) return;
        try {
            controller.loadRecord(recent);
            if (controller.getState() == GameState.GAME_OVER) {
                reviewRecord = recent;
                reviewing = true;
                reviewPly = recent.moves.size();
                boardCanvas.setBoard(recent.boardAtPly(reviewPly));
                boardCanvas.clearSelection();
            }
        } catch (Exception ex) {
            System.err.println("[Record] 最近对局无法恢复: " + ex.getMessage());
        }
    }

    private void jumpToPly(int ply) {
        if (controller.getState() == GameState.AI_THINKING) return;
        if (!reviewing) {
            reviewRecord = controller.exportRecord();
            reviewing = true;
        }
        if (reviewRecord == null) reviewRecord = controller.exportRecord();
        reviewPly = Math.max(0, Math.min(ply, reviewRecord.moves.size()));
        boardCanvas.setBoard(reviewRecord.boardAtPly(reviewPly));
        boardCanvas.clearSelection();
        refreshMoveList();
        updateReviewUi();
    }

    private void exitReview() {
        if (!reviewing) return;
        if (controller.getState() == GameState.GAME_OVER) return;
        reviewing = false;
        reviewPly = 0;
        boardCanvas.setBoard(controller.getSession().getBoard());
        boardCanvas.clearSelection();
        refreshMoveList();
        updateReviewUi();
        statusLabel.setText(controller.getCurrentTurn() == com.chess.model.Color.RED ? "红方回合" : "AI思考中...");
    }

    private void updateReviewUi() {
        if (reviewing && reviewRecord != null) {
            reviewInfo.setText("复盘 第 " + reviewPly + " / " + reviewRecord.moves.size() + " 步");
            statusLabel.setText("复盘模式");
            updateEvalForPly(reviewPly);
        } else {
            reviewInfo.setText("");
            updateEvalForPly(0);
        }
        updateActionStates();
    }

    private void updateActionStates() {
        boolean thinking = controller.getState() == GameState.AI_THINKING;
        boolean playerTurn = controller.getState() == GameState.PLAYER_TURN;
        undoBtn.setDisable(reviewing || thinking || !controller.canUndo());
        resignBtn.setDisable(reviewing || !playerTurn);
        drawBtn.setDisable(reviewing || !playerTurn);
        returnBtn.setDisable(!reviewing || controller.getState() == GameState.GAME_OVER);
        if (puzzleMode) {
            hintBtn.setDisable(currentPuzzle == null || !playerTurn);
            puzzleRestartBtn.setDisable(currentPuzzle == null);
            puzzleBackBtn.setDisable(false);
        }
    }

    private void refreshMoveList() {
        if (moveList == null) return;
        GameRecord rec = reviewing && reviewRecord != null ? reviewRecord : controller.exportRecord();
        if (rec == null) return;
        suppressSelection = true;
        moveList.getItems().clear();
        for (int i = 0; i < rec.moves.size(); i++) {
            MoveRecord mr = rec.moves.get(i);
            PlyAnalysis pa = analysisMap.get(i + 1);
            moveList.getItems().add(new MoveItem(i + 1, mr, pa));
        }
        int highlight = reviewing ? reviewPly : rec.moves.size();
        if (highlight >= 1 && highlight <= moveList.getItems().size()) {
            moveList.getSelectionModel().select(highlight - 1);
            moveList.scrollTo(highlight - 1);
        } else {
            moveList.getSelectionModel().clearSelection();
        }
        suppressSelection = false;
    }

    // === 棋谱文件 / FEN ===

    private void saveRecord() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("保存棋谱");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("象棋棋谱 (*.xq.json)", "*.xq.json"));
        String defaultName = "对局-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".xq.json";
        chooser.setInitialFileName(defaultName);
        File file = chooser.showSaveDialog(stage);
        if (file == null) return;
        try {
            Path path = file.toPath();
            if (!path.getFileName().toString().endsWith(".json")) {
                path = path.resolveSibling(path.getFileName() + ".xq.json");
            }
            RecordStore.save(path, controller.exportRecord());
            info("保存成功", "棋谱已保存到:\n" + path.toAbsolutePath());
        } catch (Exception ex) {
            error("保存失败", ex.getMessage());
        }
    }

    private void openRecord() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("打开棋谱");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("象棋棋谱 (*.xq.json)", "*.xq.json", "*.json"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        try {
            GameRecord rec = RecordStore.load(file.toPath());
            cancelAnalysis();
            reviewing = false;
            reviewPly = 0;
            reviewRecord = null;
            analysisMap.clear();
            controller.loadRecord(rec);
            RecordStore.saveRecent(rec);
            if (controller.getState() == GameState.GAME_OVER) {
                reviewRecord = rec;
                reviewing = true;
                reviewPly = rec.moves.size();
                boardCanvas.setBoard(rec.boardAtPly(reviewPly));
                boardCanvas.clearSelection();
            }
            refreshMoveList();
            updateReviewUi();
        } catch (Exception ex) {
            error("打开棋谱失败", ex.getMessage());
        }
    }

    private void importFen() {
        TextInputDialog dialog = new TextInputDialog(controller.exportFen());
        dialog.setTitle("导入 FEN");
        dialog.setHeaderText("输入 FEN 局面（非法 FEN 不会改变当前对局）");
        dialog.setContentText("FEN:");
        Optional<String> result = dialog.showAndWait();
        if (result.isEmpty()) return;
        try {
            cancelAnalysis();
            reviewing = false;
            reviewPly = 0;
            reviewRecord = null;
            analysisMap.clear();
            controller.loadPosition(result.get().trim());
            RecordStore.saveRecent(controller.exportRecord());
            refreshMoveList();
            updateReviewUi();
        } catch (IllegalArgumentException ex) {
            error("FEN 非法", ex.getMessage());
        }
    }

    private void exportFen() {
        String fen = controller.exportFen();
        ClipboardContent content = new ClipboardContent();
        content.putString(fen);
        Clipboard.getSystemClipboard().setContent(content);
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("导出 FEN");
        alert.setHeaderText("当前局面 FEN（已复制到剪贴板）");
        TextField field = new TextField(fen);
        field.setEditable(false);
        field.setPrefWidth(520);
        alert.getDialogPane().setContent(field);
        alert.showAndWait();
    }

    private void showEngineSettings() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("引擎设置");
        dialog.setHeaderText("外部 UCCI 引擎（如 Pikafish / ElephantEye）\n不可用时自动回退内置引擎");

        CheckBox enableBox = new CheckBox("启用外部引擎（分析 / 困难难度）");
        enableBox.setSelected(EngineSettings.isExternalEnabled());

        TextField pathField = new TextField(EngineSettings.getEnginePath());
        pathField.setPrefWidth(320);
        Button browseBtn = new Button("浏览...");
        browseBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("选择引擎可执行文件");
            File f = chooser.showOpenDialog(stage);
            if (f != null) pathField.setText(f.getAbsolutePath());
        });
        HBox pathRow = new HBox(6, pathField, browseBtn);

        TextField depthField = new TextField(String.valueOf(EngineSettings.getEngineDepth()));
        depthField.setPrefWidth(80);

        Button testBtn = new Button("测试连接");
        Label testResult = new Label("");
        testBtn.setOnAction(e -> {
            String path = pathField.getText().trim();
            if (path.isEmpty()) {
                testResult.setText("请先选择引擎文件");
                return;
            }
            testResult.setText("正在测试...");
            ElephantEyeEngine engine = new ElephantEyeEngine(path, 1);
            boolean ok = engine.testConnection();
            engine.shutdown();
            testResult.setText(ok ? "连接成功" : "连接失败（请检查路径与 UCCI 支持）");
        });

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(10);
        grid.setPadding(new Insets(10));
        grid.add(enableBox, 0, 0, 2, 1);
        grid.add(new Label("引擎路径:"), 0, 1);
        grid.add(pathRow, 1, 1);
        grid.add(new Label("搜索深度:"), 0, 2);
        grid.add(depthField, 1, 2);
        grid.add(testBtn, 0, 3);
        grid.add(testResult, 1, 3);

        ButtonType saveType = new ButtonType("保存", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, cancelType);
        dialog.getDialogPane().setContent(grid);

        Optional<ButtonType> res = dialog.showAndWait();
        if (res.isPresent() && res.get() == saveType) {
            int depth = EngineSettings.getEngineDepth();
            try {
                depth = Integer.parseInt(depthField.getText().trim());
            } catch (NumberFormatException ignored) {
            }
            EngineSettings.set(enableBox.isSelected(), pathField.getText(), depth);
        }
    }

    // === 分析 ===

    private void startAnalysis() {
        if (analysisThread != null && analysisThread.isAlive()) return;
        GameRecord rec = reviewing && reviewRecord != null ? reviewRecord : controller.exportRecord();
        if (rec == null || rec.moves.isEmpty()) {
            info("无法分析", "当前没有可分析的着法");
            return;
        }
        analysisMap.clear();
        refreshMoveList();
        analysisCancel = new AtomicBoolean(false);
        analyzeBtn.setDisable(true);
        cancelAnalyzeBtn.setDisable(false);
        analysisProgress.setText("分析中 0/" + rec.moves.size());

        ElephantEyeEngine external = null;
        if (EngineSettings.isExternalEnabled() && !EngineSettings.getEnginePath().isEmpty()) {
            ElephantEyeEngine candidate = new ElephantEyeEngine(
                    EngineSettings.getEnginePath(), EngineSettings.getEngineDepth());
            if (candidate.testConnection()) {
                external = candidate;
            } else {
                candidate.shutdown();
            }
        }
        final ElephantEyeEngine extEngine = external;

        analysisThread = new Thread(() -> {
            try {
                RecordAnalyzer.analyzeAll(rec, extEngine, (pa, done, total) -> Platform.runLater(() -> {
                    analysisMap.put(pa.ply, pa);
                    analysisProgress.setText("分析中 " + done + "/" + total);
                    refreshMoveList();
                    updateEvalForPly(reviewing ? reviewPly : rec.moves.size());
                }), () -> analysisCancel != null && analysisCancel.get());
            } finally {
                if (extEngine != null) extEngine.shutdown();
                Platform.runLater(() -> {
                    analyzeBtn.setDisable(false);
                    cancelAnalyzeBtn.setDisable(true);
                    analysisProgress.setText(analysisCancel != null && analysisCancel.get() ? "分析已取消" : "分析完成");
                    analysisThread = null;
                });
            }
        }, "analysis-worker");
        analysisThread.setDaemon(true);
        analysisThread.start();
    }

    private void cancelAnalysis() {
        if (analysisCancel != null) analysisCancel.set(true);
    }

    private void updateEvalForPly(int ply) {
        PlyAnalysis pa = ply >= 1 ? analysisMap.get(ply) : null;
        if (pa == null) {
            evalBar.setProgress(0.5);
            evalLabel.setText("评估: -");
            return;
        }
        double clamped = Math.max(-1000, Math.min(1000, pa.redScore));
        evalBar.setProgress(0.5 + clamped / 2000.0);
        String mark = "BLUNDER".equals(pa.classification) ? " 严重失误"
                : "MISTAKE".equals(pa.classification) ? " 失误" : "";
        evalLabel.setText(String.format("评估: %+d%s%s", pa.redScore,
                pa.bestNotation.isEmpty() ? "" : "  最佳: " + pa.bestNotation, mark));
    }

    private void info(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private void error(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message == null ? "未知错误" : message);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private static class MoveItem {
        final int ply;
        final MoveRecord record;
        final PlyAnalysis analysis;

        MoveItem(int ply, MoveRecord record, PlyAnalysis analysis) {
            this.ply = ply;
            this.record = record;
            this.analysis = analysis;
        }

        String display() {
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("%3d. %s", ply, record.notation == null ? "" : record.notation));
            if (analysis != null) {
                if ("BLUNDER".equals(analysis.classification)) sb.append("  ??");
                else if ("MISTAKE".equals(analysis.classification)) sb.append("  ?");
                sb.append(String.format("  (%+d)", analysis.redScore));
            }
            return sb.toString();
        }

        @Override
        public String toString() {
            return display();
        }
    }
}
