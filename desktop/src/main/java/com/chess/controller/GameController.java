package com.chess.controller;

import com.chess.ai.Difficulty;
import com.chess.game.GameListener;
import com.chess.game.GameSession;
import com.chess.game.GameState;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.Piece;
import com.chess.view.BoardCanvas;
import javafx.application.Platform;
import javafx.scene.control.Alert;

import java.util.List;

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
    private StatusListener statusListener;

    public GameController(BoardCanvas canvas, Difficulty difficulty) {
        this.canvas = canvas;
        this.session = new GameSession(new FxAiRunner(), difficulty);
        this.session.setListener(this);
        this.canvas.setBoard(session.getBoard());
    }

    public void setStatusListener(StatusListener listener) {
        this.statusListener = listener;
    }

    public void onCellClick(int row, int col) {
        session.onCellClick(row, col);
    }

    public void restart(Difficulty difficulty) {
        session.restart(difficulty);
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

    // === GameListener：GameSession → JavaFX ===

    @Override
    public void onBoardChanged() {
        canvas.setBoard(session.getBoard());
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
            Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
            alert.setTitle("游戏结束");
            alert.showAndWait();
        });
    }
}
