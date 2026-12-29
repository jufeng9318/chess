package com.chess.web;

import com.chess.ai.Difficulty;
import com.chess.game.AiRunner;
import com.chess.game.GameListener;
import com.chess.game.GameSession;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.Piece;
import org.teavm.jso.JSExport;

import java.util.List;

/**
 * TeaVM 导出桥接：把 core 的 GameSession 暴露给网页 JS。
 * 所有方法返回 JSON 字符串或简单文本，避免依赖 JSO 类型。
 */
public class ChessWebBridge {
    private static GameSession session;
    private static Difficulty difficulty = Difficulty.MEDIUM;
    private static String lastStatus = "红方回合";
    private static String lastGameOver = "";
    private static PendingAiRunner aiRunner;

    /** TeaVM 入口：脚本加载时执行 */
    public static void main(String[] args) {
        chessNewGame(1);
    }

    @JSExport
    public static String chessVersion() {
        return "xiangqi-core 1.0.0";
    }

    @JSExport
    public static String chessNewGame(int difficultyIndex) {
        difficulty = toDifficulty(difficultyIndex);
        aiRunner = new PendingAiRunner();
        lastStatus = "红方回合";
        lastGameOver = "";
        session = new GameSession(aiRunner, difficulty);
        session.setListener(new GameListener() {
            @Override
            public void onBoardChanged() {
            }

            @Override
            public void onSelectionChanged(Piece selected, List<Move> validMoves) {
            }

            @Override
            public void onStatusChanged(String status) {
                lastStatus = status;
            }

            @Override
            public void onGameOver(String message) {
                lastGameOver = message;
            }
        });
        return stateJson();
    }

    @JSExport
    public static String chessRestart(int difficultyIndex) {
        if (session == null) return chessNewGame(difficultyIndex);
        difficulty = toDifficulty(difficultyIndex);
        lastStatus = "红方回合";
        lastGameOver = "";
        session.restart(difficulty);
        return stateJson();
    }

    @JSExport
    public static String chessClickCell(int row, int col) {
        if (session == null) chessNewGame(1);
        session.onCellClick(row, col);
        return stateJson();
    }

    @JSExport
    public static String chessApplyAiMove(int fromRow, int fromCol, int toRow, int toCol) {
        if (session == null) return "{}";
        session.applyAiMove(fromRow, fromCol, toRow, toCol);
        return stateJson();
    }

    @JSExport
    public static String chessUndo() {
        if (session == null) return "{}";
        session.undoMove();
        return stateJson();
    }

    @JSExport
    public static String chessGetState() {
        if (session == null) chessNewGame(1);
        return stateJson();
    }

    private static Difficulty toDifficulty(int idx) {
        switch (idx) {
            case 0:
                return Difficulty.EASY;
            case 2:
                return Difficulty.HARD;
            default:
                return Difficulty.MEDIUM;
        }
    }

    private static String stateJson() {
        if (session == null) return "{}";
        StringBuilder sb = new StringBuilder();
        sb.append("{\"state\":\"").append(session.getState().name()).append('"');
        sb.append(",\"turn\":\"").append(session.getCurrentTurn().name()).append('"');
        sb.append(",\"status\":\"").append(escape(lastStatus)).append('"');
        sb.append(",\"gameOver\":\"").append(escape(lastGameOver)).append('"');
        sb.append(",\"difficulty\":\"").append(session.getDifficulty().name()).append('"');
        sb.append(",\"canUndo\":").append(session.canUndo());
        sb.append(",\"aiPending\":").append(aiRunner != null && aiRunner.hasPending());

        Piece sel = session.getSelectedPiece();
        sb.append(",\"selected\":");
        if (sel == null) {
            sb.append("null");
        } else {
            sb.append("{\"row\":").append(sel.row).append(",\"col\":").append(sel.col).append('}');
        }

        sb.append(",\"validMoves\":[");
        List<Move> moves = session.getValidMoves();
        for (int i = 0; i < moves.size(); i++) {
            Move m = moves.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"fromRow\":").append(m.fromRow)
                    .append(",\"fromCol\":").append(m.fromCol)
                    .append(",\"toRow\":").append(m.toRow)
                    .append(",\"toCol\":").append(m.toCol).append('}');
        }

        sb.append("],\"pieces\":[");
        Board board = session.getBoard();
        boolean first = true;
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                Piece p = board.get(r, c);
                if (p == null) continue;
                if (!first) sb.append(',');
                first = false;
                sb.append("{\"row\":").append(r)
                        .append(",\"col\":").append(c)
                        .append(",\"color\":\"").append(p.color.name()).append('"')
                        .append(",\"type\":\"").append(p.type.name()).append('"')
                        .append(",\"char\":\"").append(escape(p.getChar())).append("\"}");
            }
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** 第 3 步占位：记录待回调，第 5 步替换为 Web Worker 调度 */
    private static class PendingAiRunner implements AiRunner {
        private MoveCallback pending;

        @Override
        public void requestMove(Board boardCopy, Color color, Difficulty d, MoveCallback callback) {
            pending = callback;
        }

        @Override
        public void cancel() {
            pending = null;
        }

        boolean hasPending() {
            return pending != null;
        }
    }
}
