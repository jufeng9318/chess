package com.chess.web;

import com.chess.ai.ChessAI;
import com.chess.ai.Difficulty;
import com.chess.ai.RecordAnalysis;
import com.chess.game.AiRunner;
import com.chess.game.GameListener;
import com.chess.game.GameRecord;
import com.chess.game.GameSession;
import com.chess.game.GameState;
import com.chess.game.MoveRecord;
import com.chess.game.PlyAnalysis;
import com.chess.game.PuzzleHint;
import com.chess.game.puzzle.Puzzle;
import com.chess.game.puzzle.PuzzleLibrary;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.FenCodec;
import com.chess.model.Move;
import com.chess.model.MoveValidator;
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
    private static int aiRequestSeq = 0;
    private static PuzzleLibrary puzzleLibrary;
    private static Puzzle activePuzzle;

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
        activePuzzle = null;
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
        activePuzzle = null;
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

    /** 兼容旧接口：直接应用一步 AI 着法 */
    @JSExport
    public static String chessApplyAiMove(int fromRow, int fromCol, int toRow, int toCol) {
        if (session == null) return "{}";
        if (aiRunner != null) aiRunner.clearPending();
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
    public static String chessResign() {
        if (session == null) return "{}";
        session.resign();
        return stateJson();
    }

    @JSExport
    public static String chessAgreeDraw() {
        if (session == null) return "{}";
        session.agreeDraw();
        return stateJson();
    }

    @JSExport
    public static String chessGetState() {
        if (session == null) chessNewGame(1);
        return stateJson();
    }

    /**
     * 取出待派发给 Web Worker 的 AI 请求；无请求或已派发时返回空串。
     */
    @JSExport
    public static String chessPendingAiRequest() {
        if (session == null || aiRunner == null) return "";
        if (session.getState() != GameState.AI_THINKING) return "";
        if (!aiRunner.hasPending() || aiRunner.dispatched) return "";

        aiRunner.dispatched = true;
        StringBuilder sb = new StringBuilder();
        sb.append("{\"requestId\":").append(aiRunner.requestId);
        sb.append(",\"fen\":\"").append(escape(FenCodec.format(aiRunner.boardCopy, aiRunner.color))).append('"');
        sb.append(",\"color\":\"").append(aiRunner.color.name()).append('"');
        sb.append(",\"difficulty\":").append(aiRunner.difficulty.ordinal()).append('}');
        return sb.toString();
    }

    /**
     * 应用 Worker 返回的 AI 着法；requestId 不匹配或状态不符时忽略。
     */
    @JSExport
    public static String chessApplyAiResult(int requestId, int fromRow, int fromCol, int toRow, int toCol) {
        if (session == null || aiRunner == null) return "{}";
        if (session.getState() != GameState.AI_THINKING) return stateJson();
        if (!aiRunner.hasPending() || aiRunner.requestId != requestId) return stateJson();

        Piece piece = aiRunner.boardCopy.get(fromRow, fromCol);
        Move move = piece != null ? new Move(piece, toRow, toCol) : null;
        aiRunner.deliver(move);
        return stateJson();
    }

    /**
     * Worker 专用：解析 FEN 并调用单线程 ChessAI，返回着法 JSON 或 "{}"。
     */
    @JSExport
    public static String chessFindBestMove(String fen, int colorIndex, int difficultyIndex) {
        try {
            Board board = FenCodec.parse(fen);
            Color color = colorIndex == 0 ? Color.RED : Color.BLACK;
            Difficulty d = toDifficulty(difficultyIndex);
            ChessAI ai = new ChessAI(d);
            // Web 端与桌面端共用 Difficulty 配置，按难度使用更短的时限
            ai.setHardTimeLimitMs(d.webHardTimeLimitMs);
            ai.setSoftTimeLimitMs(d.webSoftTimeLimitMs);
            Move move = ai.getBestMove(board, color);
            if (move == null) return "{}";
            return "{\"fromRow\":" + move.fromRow
                    + ",\"fromCol\":" + move.fromCol
                    + ",\"toRow\":" + move.toRow
                    + ",\"toCol\":" + move.toCol + "}";
        } catch (Exception e) {
            return "{}";
        }
    }

    // === 棋谱 / FEN / 复盘 / 分析导出 ===

    @JSExport
    public static String chessExportRecord() {
        ensureSession();
        return session.exportRecord().toJson();
    }

    @JSExport
    public static String chessLoadRecord(String json) {
        ensureSession();
        try {
            GameRecord record = GameRecord.fromJson(json);
            session.loadRecord(record);
            activePuzzle = null;
            return stateJson();
        } catch (Exception e) {
            return errorJson(e.getMessage());
        }
    }

    @JSExport
    public static String chessImportFen(String fen) {
        ensureSession();
        try {
            session.loadPosition(fen);
            activePuzzle = null;
            return stateJson();
        } catch (Exception e) {
            return errorJson(e.getMessage());
        }
    }

    @JSExport
    public static String chessExportFen() {
        ensureSession();
        return FenCodec.format(session.getBoard(), session.getCurrentTurn());
    }

    private static void ensureSession() {
        if (session == null) chessNewGame(1);
    }

    // === 残局闯关 ===

    /** 解析关卡库文本并返回关卡列表 JSON */
    @JSExport
    public static String chessLoadPuzzles(String text) {
        try {
            puzzleLibrary = PuzzleLibrary.fromText(text);
            StringBuilder sb = new StringBuilder();
            sb.append("{\"count\":").append(puzzleLibrary.size()).append(",\"puzzles\":[");
            boolean first = true;
            for (Puzzle p : puzzleLibrary.getAll()) {
                if (!first) sb.append(',');
                first = false;
                sb.append("{\"id\":\"").append(escape(p.id)).append('"')
                        .append(",\"title\":\"").append(escape(p.title)).append('"')
                        .append(",\"source\":\"").append(escape(p.source)).append('"')
                        .append(",\"player\":\"").append(p.player.name()).append('"')
                        .append(",\"moveLimit\":").append(p.moveLimit)
                        .append(",\"hint\":\"").append(escape(p.hint)).append('"')
                        .append(",\"difficulty\":\"").append(p.difficulty.name()).append('"')
                        .append(",\"moves\":").append(p.solution.size()).append('}');
            }
            sb.append("]}");
            return sb.toString();
        } catch (Exception e) {
            return errorJson(e.getMessage());
        }
    }

    /** 开始指定 id 的残局关卡 */
    @JSExport
    public static String chessStartPuzzle(String id) {
        ensureSession();
        if (puzzleLibrary == null) return errorJson("关卡库尚未加载");
        Puzzle p = puzzleLibrary.findById(id);
        if (p == null) return errorJson("未知关卡: " + id);
        lastGameOver = "";
        activePuzzle = p;
        difficulty = Difficulty.MEDIUM;
        session.startFrom(p.fen, p.player, Difficulty.MEDIUM, p.moveLimit);
        session.setPuzzleSolution(p.solution);
        return stateJson();
    }

    /** 当前残局局面提示；无法提示时返回 "{}" */
    @JSExport
    public static String chessHint() {
        ensureSession();
        PuzzleHint h = session.requestHint();
        if (h == null) return "{}";
        return "{\"fromRow\":" + h.fromRow
                + ",\"fromCol\":" + h.fromCol
                + ",\"toRow\":" + h.toRow
                + ",\"toCol\":" + h.toCol
                + ",\"fromSolution\":" + h.fromSolution
                + ",\"hintCount\":" + session.getHintCount() + "}";
    }

    /** 残局相关状态（含步数、提示次数、关卡信息） */
    @JSExport
    public static String chessPuzzleState() {
        ensureSession();
        return stateJson();
    }

    /** 根据棋谱与步数生成只读复盘局面 JSON */
    @JSExport
    public static String chessReplayState(String recordJson, int ply) {
        try {
            GameRecord record = GameRecord.fromJson(recordJson);
            int clamped = Math.max(0, Math.min(ply, record.moves.size()));
            Board board = record.boardAtPly(clamped);
            Color turn = record.sideAtPly(clamped);
            StringBuilder sb = new StringBuilder();
            sb.append("{\"ply\":").append(clamped);
            sb.append(",\"turn\":\"").append(turn.name()).append('"');
            sb.append(",\"fen\":\"").append(escape(FenCodec.format(board, turn))).append('"');
            sb.append(",\"inCheck\":").append(MoveValidator.isCheck(board, turn));
            sb.append(",\"selected\":null,\"validMoves\":[],\"pieces\":");
            appendPieces(sb, board);
            sb.append(",\"lastMove\":");
            if (clamped == 0) {
                sb.append("null");
            } else {
                MoveRecord m = record.moves.get(clamped - 1);
                sb.append("{\"fromRow\":").append(m.fromRow)
                        .append(",\"fromCol\":").append(m.fromCol)
                        .append(",\"toRow\":").append(m.toRow)
                        .append(",\"toCol\":").append(m.toCol).append('}');
            }
            sb.append('}');
            return sb.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    /** 分析棋谱第 plyIndex 步（0-based），返回分析结果 JSON */
    @JSExport
    public static String chessAnalyzePly(String recordJson, int plyIndex) {
        try {
            GameRecord record = GameRecord.fromJson(recordJson);
            if (plyIndex < 0 || plyIndex >= record.moves.size()) return "{}";
            PlyAnalysis pa = RecordAnalysis.analyzePly(record, plyIndex);
            return "{\"ply\":" + pa.ply
                    + ",\"bestScore\":" + pa.bestScore
                    + ",\"actualScore\":" + pa.actualScore
                    + ",\"redScore\":" + pa.redScore
                    + ",\"loss\":" + pa.loss
                    + ",\"classification\":\"" + pa.classification + "\""
                    + ",\"bestNotation\":\"" + escape(pa.bestNotation) + "\"}";
        } catch (Exception e) {
            return "{}";
        }
    }

    private static void appendPieces(StringBuilder sb, Board board) {
        sb.append('[');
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
        sb.append(']');
    }

    private static String errorJson(String message) {
        return "{\"error\":\"" + escape(message == null ? "未知错误" : message) + "\"}";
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
        Board board = session.getBoard();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"state\":\"").append(session.getState().name()).append('"');
        sb.append(",\"turn\":\"").append(session.getCurrentTurn().name()).append('"');
        sb.append(",\"playerColor\":\"").append(session.getPlayerColor().name()).append('"');
        sb.append(",\"status\":\"").append(escape(lastStatus)).append('"');
        sb.append(",\"gameOver\":\"").append(escape(lastGameOver)).append('"');
        sb.append(",\"difficulty\":\"").append(session.getDifficulty().name()).append('"');
        sb.append(",\"canUndo\":").append(session.canUndo());
        sb.append(",\"aiPending\":").append(aiRunner != null && aiRunner.hasPending());
        sb.append(",\"inCheck\":").append(session.getState() != GameState.GAME_OVER
                && MoveValidator.isCheck(board, session.getCurrentTurn()));
        sb.append(",\"fen\":\"").append(escape(FenCodec.format(board, session.getCurrentTurn()))).append('"');
        sb.append(",\"result\":\"").append(escape(session.getResult())).append('"');
        sb.append(",\"puzzleId\":");
        if (activePuzzle == null) {
            sb.append("null");
        } else {
            sb.append('"').append(escape(activePuzzle.id)).append('"');
        }
        sb.append(",\"puzzleTitle\":");
        if (activePuzzle == null) {
            sb.append("null");
        } else {
            sb.append('"').append(escape(activePuzzle.title)).append('"');
        }
        sb.append(",\"puzzleHint\":");
        if (activePuzzle == null) {
            sb.append("null");
        } else {
            sb.append('"').append(escape(activePuzzle.hint)).append('"');
        }
        sb.append(",\"moveLimit\":").append(session.getPlayerMoveLimit());
        sb.append(",\"moveCount\":").append(session.getPlayerMoveCount());
        sb.append(",\"hintCount\":").append(session.getHintCount());
        sb.append(",\"solutionIndex\":").append(session.getSolutionIndex());
        sb.append(",\"deviated\":").append(session.isDeviated());

        Move last = session.getLastMove();
        sb.append(",\"lastMove\":");
        if (last == null) {
            sb.append("null");
        } else {
            sb.append("{\"fromRow\":").append(last.fromRow)
                    .append(",\"fromCol\":").append(last.fromCol)
                    .append(",\"toRow\":").append(last.toRow)
                    .append(",\"toCol\":").append(last.toCol).append('}');
        }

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

    /** 记录待派发/待回调的 AI 请求，由 Worker 结果触发回调 */
    private static class PendingAiRunner implements AiRunner {
        private MoveCallback pending;
        private Board boardCopy;
        private Color color;
        private Difficulty difficulty;
        private int requestId;
        private boolean dispatched;

        @Override
        public void requestMove(Board boardCopy, Color color, Difficulty d, MoveCallback callback) {
            this.pending = callback;
            this.boardCopy = boardCopy;
            this.color = color;
            this.difficulty = d;
            this.requestId = ++aiRequestSeq;
            this.dispatched = false;
        }

        @Override
        public void cancel() {
            pending = null;
            boardCopy = null;
            dispatched = false;
        }

        boolean hasPending() {
            return pending != null;
        }

        void clearPending() {
            pending = null;
            dispatched = false;
        }

        void deliver(Move move) {
            MoveCallback cb = pending;
            pending = null;
            boardCopy = null;
            dispatched = false;
            if (cb != null) cb.onMove(move);
        }
    }
}
