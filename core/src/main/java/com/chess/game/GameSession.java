package com.chess.game;

import com.chess.ai.Difficulty;
import com.chess.model.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 无 UI 依赖的对局状态机：选子、落子、悔棋、重开、AI 回合与胜负判定。
 * 通过 {@link GameListener} 通知界面，通过 {@link AiRunner} 异步请求 AI 着法。
 */
public class GameSession {
    private final AiRunner aiRunner;
    private final Color playerColor = Color.RED;

    private GameListener listener;
    private Board board;
    private GameState state;
    private Color currentTurn;
    private Difficulty difficulty;

    private Piece selectedPiece;
    private List<Move> validMoves = new ArrayList<>();
    private final List<Move> moveHistory = new ArrayList<>();
    private boolean canUndo = false;
    private int aiGeneration = 0;

    public GameSession(AiRunner aiRunner, Difficulty difficulty) {
        this.aiRunner = aiRunner;
        this.difficulty = difficulty;
        this.board = new Board();
        this.board.init();
        this.state = GameState.PLAYER_TURN;
        this.currentTurn = Color.RED;
    }

    public void setListener(GameListener listener) {
        this.listener = listener;
    }

    /** 玩家点击棋盘格子 */
    public void onCellClick(int row, int col) {
        if (state != GameState.PLAYER_TURN || currentTurn != playerColor) return;

        Piece clicked = board.get(row, col);

        if (selectedPiece == null) {
            if (clicked != null && clicked.color == playerColor) {
                selectPiece(clicked);
            }
        } else {
            if (isValidMove(row, col)) {
                executeMove(selectedPiece, row, col);
            } else if (clicked != null && clicked.color == playerColor) {
                selectPiece(clicked);
            } else {
                clearSelection();
            }
        }
    }

    private void selectPiece(Piece piece) {
        selectedPiece = piece;
        validMoves = MoveValidator.getLegalMoves(board, piece);
        validMoves = MoveValidator.filterMovesCausingOwnCheck(board, validMoves);
        notifySelection();
    }

    private void clearSelection() {
        selectedPiece = null;
        validMoves = new ArrayList<>();
        notifySelection();
    }

    private boolean isValidMove(int row, int col) {
        for (Move m : validMoves) {
            if (m.toRow == row && m.toCol == col) return true;
        }
        return false;
    }

    private Move findMove(Piece piece, int toRow, int toCol) {
        for (Move m : validMoves) {
            if (m.piece == piece && m.toRow == toRow && m.toCol == toCol) return m;
        }
        return null;
    }

    private Move findMoveByCoords(int fromRow, int fromCol, int toRow, int toCol) {
        Piece piece = board.get(fromRow, fromCol);
        if (piece == null) return null;
        List<Move> moves = MoveValidator.getLegalMoves(board, piece);
        moves = MoveValidator.filterMovesCausingOwnCheck(board, moves);
        for (Move m : moves) {
            if (m.toRow == toRow && m.toCol == toCol) return m;
        }
        return null;
    }

    private void executeMove(Piece piece, int toRow, int toCol) {
        Move move = findMove(piece, toRow, toCol);
        if (move == null) return;

        move.execute(board);
        moveHistory.add(move);
        canUndo = true;
        clearSelection();

        if (checkGameOver()) return;

        currentTurn = currentTurn.opposite();
        notifyBoardChanged();

        if (currentTurn == aiColor()) {
            notifyStatus("AI思考中...");
            startAIThinking();
        }
    }

    private Color aiColor() {
        return playerColor == Color.RED ? Color.BLACK : Color.RED;
    }

    private void startAIThinking() {
        state = GameState.AI_THINKING;
        final int generation = ++aiGeneration;
        final Board boardCopy = board.copy();
        final Color aiColor = aiColor();
        final Difficulty d = difficulty;

        aiRunner.requestMove(boardCopy, aiColor, d, resultMove -> {
            // 丢弃重开/悔棋后过期的搜索结果
            if (generation != aiGeneration || state != GameState.AI_THINKING) return;
            if (resultMove == null) {
                state = GameState.GAME_OVER;
                onGameOver(playerColor);
                return;
            }
            applyAiMove(resultMove.fromRow, resultMove.fromCol, resultMove.toRow, resultMove.toCol);
        });
    }

    /** 将 AI 返回的着法写回棋盘 */
    public void applyAiMove(int fromRow, int fromCol, int toRow, int toCol) {
        if (state != GameState.AI_THINKING) return;

        Move actualMove = findMoveByCoords(fromRow, fromCol, toRow, toCol);
        if (actualMove != null) {
            actualMove.execute(board);
            moveHistory.add(actualMove);
            notifyBoardChanged();

            if (!checkGameOver()) {
                currentTurn = currentTurn.opposite();
                state = GameState.PLAYER_TURN;
                notifyStatus("红方回合");
            }
        } else {
            state = GameState.GAME_OVER;
            onGameOver(playerColor);
        }
    }

    private boolean checkGameOver() {
        Color enemy = currentTurn.opposite();
        List<Move> enemyMoves = MoveValidator.getAllLegalMoves(board, enemy);

        if (enemyMoves.isEmpty()) {
            state = GameState.GAME_OVER;
            if (MoveValidator.isCheck(board, enemy)) {
                onGameOver(currentTurn);
            } else {
                onDraw();
            }
            notifyStatus("游戏结束");
            return true;
        }
        return false;
    }

    private void onGameOver(Color winner) {
        String msg = (winner == playerColor)
                ? "恭喜！你赢了！" : "AI 获胜！再来一局？";
        if (listener != null) listener.onGameOver(msg);
    }

    private void onDraw() {
        if (listener != null) listener.onGameOver("和棋！");
    }

    public void restart(Difficulty difficulty) {
        aiGeneration++;
        aiRunner.cancel();
        this.difficulty = difficulty;
        this.board = new Board();
        this.board.init();
        this.state = GameState.PLAYER_TURN;
        this.currentTurn = Color.RED;
        this.selectedPiece = null;
        this.validMoves = new ArrayList<>();
        this.moveHistory.clear();
        this.canUndo = false;
        notifyBoardChanged();
        notifySelection();
        notifyStatus("红方回合");
    }

    /** 悔棋：撤销 AI 的步和玩家的步，回到玩家走子前 */
    public void undoMove() {
        if (moveHistory.isEmpty() || !canUndo) return;
        if (state == GameState.AI_THINKING || state == GameState.GAME_OVER) return;

        if (currentTurn == playerColor && moveHistory.size() >= 2) {
            Move aiMove = moveHistory.remove(moveHistory.size() - 1);
            aiMove.undo(board);
        }

        if (!moveHistory.isEmpty()) {
            Move playerMove = moveHistory.remove(moveHistory.size() - 1);
            playerMove.undo(board);
        }

        if (moveHistory.isEmpty()) {
            canUndo = false;
        }
        state = GameState.PLAYER_TURN;
        currentTurn = playerColor;
        selectedPiece = null;
        validMoves = new ArrayList<>();
        notifyBoardChanged();
        notifySelection();
        notifyStatus("红方回合");
    }

    public boolean canUndo() {
        return canUndo && !moveHistory.isEmpty()
                && state != GameState.AI_THINKING && state != GameState.GAME_OVER;
    }

    private void notifyBoardChanged() {
        if (listener != null) listener.onBoardChanged();
    }

    private void notifySelection() {
        if (listener != null) listener.onSelectionChanged(selectedPiece, new ArrayList<>(validMoves));
    }

    private void notifyStatus(String status) {
        if (listener != null) listener.onStatusChanged(status);
    }

    public GameState getState()        { return state; }
    public Color getCurrentTurn()      { return currentTurn; }
    public Color getPlayerColor()      { return playerColor; }
    public Board getBoard()            { return board; }
    public Difficulty getDifficulty()  { return difficulty; }
    public Piece getSelectedPiece()    { return selectedPiece; }
    public List<Move> getValidMoves()  { return new ArrayList<>(validMoves); }
}
