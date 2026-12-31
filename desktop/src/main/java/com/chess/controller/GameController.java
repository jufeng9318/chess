package com.chess.controller;

import com.chess.ai.Difficulty;
import com.chess.game.GameListener;
import com.chess.game.GameRecord;
import com.chess.game.GameSession;
import com.chess.game.GameState;
import com.chess.game.puzzle.Puzzle;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.FenCodec;
import com.chess.model.Move;
import com.chess.model.Piece;
import com.chess.view.BoardCanvas;
import javafx.application.Platform;
import javafx.scene.control.Alert;

import java.util.List;
import java.util.function.Consumer;

/**
 * 桌面端适配器：把 {@link GameSession} 的状态回调映射到 JavaFX 界面。
 */
public class GameController implements GameListener {

    /** 状态变化监听器 */
    public interface StatusListener {
        void onStatusChange(String status);
    }

    private final BoardCanvas canvas;
    private final GameSession session;
    private final FxAiRunner aiRunner;
    private StatusListener statusListener;
    private Runnable boardChangeListener;
    private Consumer<String> gameOverListener;
    private boolean customGameOver = false;

    public GameController(BoardCanvas canvas, Difficulty difficulty) {
        this.canvas = canvas;
        this.aiRunner = new FxAiRunner();
        this.session = new GameSession(aiRunner, difficulty);
        this.session.setListener(this);
        this.canvas.setBoard(session.getBoard());
    }

    public void setStatusListener(StatusListener listener) {
        this.statusListener = listener;
    }

    public void setBoardChangeListener(Runnable listener) {
        this.boardChangeListener = listener;
    }

    public void setGameOverListener(Consumer<String> listener) {
        this.gameOverListener = listener;
    }

    /** 由界面自行处理终局提示时设为 true，跳过默认弹窗 */
    public void setCustomGameOver(boolean custom) {
        this.customGameOver = custom;
    }

    public GameSession getSession() {
        return session;
    }

    public void onCellClick(int row, int col) {
        session.onCellClick(row, col);
    }

    public void restart(Difficulty difficulty) {
        session.restart(difficulty);
    }

    /** 开始残局关卡：加载 FEN、执方、步数上限与解法 */
    public void startPuzzle(Puzzle puzzle) {
        session.startFrom(puzzle.fen, puzzle.player, Difficulty.MEDIUM, puzzle.moveLimit);
        session.setPuzzleSolution(puzzle.solution);
    }

    public void undoMove() {
        session.undoMove();
    }

    public void resign() {
        session.resign();
    }

    public void agreeDraw() {
        session.agreeDraw();
    }

    public boolean canUndo() {
        return session.canUndo();
    }

    public GameState getState() {
        return session.getState();
    }

    public Color getCurrentTurn() {
        return session.getCurrentTurn();
    }

    public Board getBoard() {
        return session.getBoard();
    }

    public GameRecord exportRecord() {
        return session.exportRecord();
    }

    public void loadRecord(GameRecord record) {
        session.loadRecord(record);
    }

    public void loadPosition(String fen) {
        session.loadPosition(fen);
    }

    public String exportFen() {
        return FenCodec.format(session.getBoard(), session.getCurrentTurn());
    }

    public void shutdown() {
        aiRunner.cancel();
    }

    // === GameListener：GameSession → JavaFX ===

    @Override
    public void onBoardChanged() {
        canvas.setBoard(session.getBoard());
        if (boardChangeListener != null) boardChangeListener.run();
    }

    @Override
    public void onSelectionChanged(Piece selected, List<Move> validMoves) {
        if (selected == null) {
            canvas.clearSelection();
        } else {
            canvas.setSelected(selected);
            canvas.setValidMoves(validMoves);
        }
    }

    @Override
    public void onStatusChanged(String status) {
        if (statusListener != null) statusListener.onStatusChange(status);
    }

    @Override
    public void onGameOver(String message) {
        Platform.runLater(() -> {
            if (!customGameOver) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
                alert.setTitle("游戏结束");
                alert.showAndWait();
            }
            if (boardChangeListener != null) boardChangeListener.run();
            if (gameOverListener != null) gameOverListener.accept(message);
        });
    }
}
