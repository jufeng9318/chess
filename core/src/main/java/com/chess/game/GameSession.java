package com.chess.game;

import com.chess.ai.AnalysisResult;
import com.chess.ai.Difficulty;
import com.chess.ai.PositionAnalyzer;
import com.chess.model.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 无 UI 依赖的对局状态机：选子、落子、悔棋、重开、AI 回合与胜负判定。
 * 通过 {@link GameListener} 通知界面，通过 {@link AiRunner} 异步请求 AI 着法。
 */
public class GameSession {
    private final AiRunner aiRunner;
    private Color playerColor = Color.RED;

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

    // === 重复局面 / 自然限着 / 长将 ===
    /** 每步走子后的局面签名，首个元素为开局局面 */
    private final List<Long> positionHistory = new ArrayList<>();
    /** 对应局面时的无吃子半回合数 */
    private final List<Integer> halfMoveClockHistory = new ArrayList<>();
    /** 第 k 个元素对应第 k+1 步走子后是否将军 */
    private final List<Boolean> moveCheckHistory = new ArrayList<>();
    /** 第 k 个元素对应第 k+1 步的走子方 */
    private final List<Color> moveColorHistory = new ArrayList<>();
    private int halfMoveClock = 0;

    // === 棋谱 ===
    private String initialFen;
    private String result = GameRecord.RESULT_UNFINISHED;

    // === 残局闯关 ===
    /** 玩家步数上限，<=0 表示不限 */
    private int playerMoveLimit = 0;
    private int playerMoveCount = 0;
    /** 内置解法序列（坐标），null 表示非残局模式 */
    private List<MoveRecord> solution;
    private int solutionIndex = 0;
    private boolean deviated = false;
    private int hintCount = 0;

    public GameSession(AiRunner aiRunner, Difficulty difficulty) {
        this.aiRunner = aiRunner;
        this.difficulty = difficulty;
        this.board = new Board();
        this.board.init();
        this.state = GameState.PLAYER_TURN;
        this.currentTurn = Color.RED;
        this.initialFen = FenCodec.format(board, Color.RED);
        resetHistory();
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
        if (currentTurn == playerColor) playerMoveCount++;
        trackSolution(move);
        clearSelection();
        recordPositionAfterMove(move, currentTurn);
        notifyBoardChanged();

        if (checkGameOver()) return;
        if (checkAdjudication()) return;
        if (playerMoveLimit > 0 && playerMoveCount >= playerMoveLimit) {
            result = playerColor == Color.RED ? GameRecord.RESULT_BLACK_WIN : GameRecord.RESULT_RED_WIN;
            endGame("步数已用完，闯关失败");
            return;
        }

        currentTurn = currentTurn.opposite();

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
            trackSolution(actualMove);
            recordPositionAfterMove(actualMove, currentTurn);
            notifyBoardChanged();

            if (!checkGameOver() && !checkAdjudication()) {
                currentTurn = currentTurn.opposite();
                state = GameState.PLAYER_TURN;
                notifyStatus(currentTurn == Color.RED ? "红方回合" : "黑方回合");
            }
        } else {
            onGameOver(playerColor);
        }
    }

    private boolean checkGameOver() {
        Color enemy = currentTurn.opposite();
        List<Move> enemyMoves = MoveValidator.getAllLegalMoves(board, enemy);

        if (enemyMoves.isEmpty()) {
            // 将死与困毙均判当前走子方胜
            onGameOver(currentTurn);
            notifyStatus("游戏结束");
            return true;
        }
        return false;
    }

    private void onGameOver(Color winner) {
        state = GameState.GAME_OVER;
        result = winner == Color.RED ? GameRecord.RESULT_RED_WIN : GameRecord.RESULT_BLACK_WIN;
        String msg = (winner == playerColor)
                ? "恭喜！你赢了！" : "AI 获胜！再来一局？";
        if (listener != null) listener.onGameOver(msg);
    }

    // === 重复局面、自然限着与长将 ===

    private void resetHistory() {
        positionHistory.clear();
        halfMoveClockHistory.clear();
        moveCheckHistory.clear();
        moveColorHistory.clear();
        halfMoveClock = 0;
        positionHistory.add(PositionKey.compute(board, currentTurn));
        halfMoveClockHistory.add(0);
    }

    private void recordPositionAfterMove(Move move, Color mover) {
        if (move.captured != null || move.piece.type == PieceType.PAWN) {
            halfMoveClock = 0;
        } else {
            halfMoveClock++;
        }
        Color nextTurn = mover.opposite();
        boolean givesCheck = MoveValidator.isCheck(board, nextTurn);
        positionHistory.add(PositionKey.compute(board, nextTurn));
        halfMoveClockHistory.add(halfMoveClock);
        moveCheckHistory.add(givesCheck);
        moveColorHistory.add(mover);
    }

    /**
     * 裁决重复局面、长将与自然限着；触发终局返回 true。
     */
    private boolean checkAdjudication() {
        int last = positionHistory.size() - 1;
        long current = positionHistory.get(last);

        int count = 0;
        int first = -1;
        for (int i = 0; i <= last; i++) {
            if (positionHistory.get(i) == current) {
                if (first < 0) first = i;
                count++;
            }
        }

        if (count >= 3) {
            Color offender = findPerpetualChecker(first, last);
            if (offender != null) {
                result = offender == Color.RED ? GameRecord.RESULT_BLACK_WIN : GameRecord.RESULT_RED_WIN;
                endGame("长将判负！");
            } else {
                result = GameRecord.RESULT_DRAW;
                endGame("三次重复局面，和棋！");
            }
            return true;
        }

        if (halfMoveClock >= 120) {
            result = GameRecord.RESULT_DRAW;
            endGame("60 回合自然限着，和棋！");
            return true;
        }
        return false;
    }

    /**
     * 在重复区间 [first, last] 内查找单方长将的走子方：
     * 该方至少走子两次且每一次都将军；双方都满足时取最后走子方。
     */
    private Color findPerpetualChecker(int first, int last) {
        Color lastMover = moveColorHistory.get(last - 1);
        Color candidate = null;
        for (Color color : Color.values()) {
            int moves = 0;
            boolean allCheck = true;
            for (int i = first + 1; i <= last; i++) {
                if (moveColorHistory.get(i - 1) == color) {
                    moves++;
                    if (!moveCheckHistory.get(i - 1)) {
                        allCheck = false;
                        break;
                    }
                }
            }
            if (moves >= 2 && allCheck) {
                if (candidate == null || color == lastMover) candidate = color;
            }
        }
        return candidate;
    }

    private void endGame(String message) {
        state = GameState.GAME_OVER;
        if (listener != null) listener.onGameOver(message);
        notifyStatus("游戏结束");
    }

    /** 玩家认输：仅在玩家回合且对局未结束时生效 */
    public void resign() {
        if (state != GameState.PLAYER_TURN || currentTurn != playerColor) return;
        result = playerColor == Color.RED ? GameRecord.RESULT_BLACK_WIN : GameRecord.RESULT_RED_WIN;
        endGame("你已认输，AI 获胜！");
    }

    /** 双方同意和棋：仅在玩家回合且对局未结束时生效 */
    public void agreeDraw() {
        if (state != GameState.PLAYER_TURN || currentTurn != playerColor) return;
        result = GameRecord.RESULT_DRAW;
        endGame("双方同意和棋！");
    }

    public void restart(Difficulty difficulty) {
        aiGeneration++;
        aiRunner.cancel();
        this.difficulty = difficulty;
        this.board = new Board();
        this.board.init();
        this.playerColor = Color.RED;
        this.state = GameState.PLAYER_TURN;
        this.currentTurn = Color.RED;
        this.selectedPiece = null;
        this.validMoves = new ArrayList<>();
        this.moveHistory.clear();
        this.canUndo = false;
        this.initialFen = FenCodec.format(board, Color.RED);
        this.result = GameRecord.RESULT_UNFINISHED;
        this.playerMoveLimit = 0;
        this.playerMoveCount = 0;
        this.solution = null;
        this.solutionIndex = 0;
        this.deviated = false;
        this.hintCount = 0;
        resetHistory();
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

        // 局面历史与无吃子计数同步回退
        while (positionHistory.size() > moveHistory.size() + 1) {
            positionHistory.remove(positionHistory.size() - 1);
            halfMoveClockHistory.remove(halfMoveClockHistory.size() - 1);
        }
        while (moveCheckHistory.size() > moveHistory.size()) {
            moveCheckHistory.remove(moveCheckHistory.size() - 1);
        }
        while (moveColorHistory.size() > moveHistory.size()) {
            moveColorHistory.remove(moveColorHistory.size() - 1);
        }
        halfMoveClock = halfMoveClockHistory.get(halfMoveClockHistory.size() - 1);

        if (moveHistory.isEmpty()) {
            canUndo = false;
        }
        recomputePuzzleCounters();
        state = GameState.PLAYER_TURN;
        currentTurn = playerColor;
        selectedPiece = null;
        validMoves = new ArrayList<>();
        notifyBoardChanged();
        notifySelection();
        notifyStatus(currentTurn == Color.RED ? "红方回合" : "黑方回合");
    }

    private void recomputePuzzleCounters() {
        playerMoveCount = 0;
        for (Move m : moveHistory) {
            if (m.piece.color == playerColor) playerMoveCount++;
        }
        solutionIndex = 0;
        deviated = false;
        if (solution == null) return;
        for (Move m : moveHistory) {
            if (!deviated && solutionIndex < solution.size()) {
                MoveRecord expected = solution.get(solutionIndex);
                if (expected.fromRow == m.fromRow && expected.fromCol == m.fromCol
                        && expected.toRow == m.toRow && expected.toCol == m.toCol) {
                    solutionIndex++;
                } else {
                    deviated = true;
                }
            } else {
                deviated = true;
            }
        }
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

    // === 棋谱与历史 ===

    /** 已走着法历史（副本） */
    public List<Move> getMoveHistory() {
        return new ArrayList<>(moveHistory);
    }

    public String getInitialFen() {
        return initialFen;
    }

    public String getResult() {
        return result;
    }

    /** 导出当前对局棋谱（含中文记谱与结果） */
    public GameRecord exportRecord() {
        GameRecord record = new GameRecord();
        record.version = GameRecord.VERSION;
        record.initialFen = initialFen;
        record.difficulty = difficulty.name();
        record.result = result;
        record.createdAt = java.time.Instant.now().toString();

        Board replay = FenCodec.parse(initialFen);
        for (Move m : moveHistory) {
            String notation = ChineseNotation.describe(replay, m);
            String captured = m.captured != null ? m.captured.getChar() : null;
            record.moves.add(new MoveRecord(m.fromRow, m.fromCol, m.toRow, m.toCol, notation, captured));
            Piece piece = replay.get(m.fromRow, m.fromCol);
            if (piece != null) {
                new Move(piece, m.toRow, m.toCol).execute(replay);
            }
        }
        return record;
    }

    /** 从棋谱恢复对局；校验失败抛出 IllegalArgumentException 且不改变当前对局 */
    public void loadRecord(GameRecord record) {
        if (record == null) throw new IllegalArgumentException("棋谱为空");
        record.validate();

        aiGeneration++;
        aiRunner.cancel();

        Board parsed = FenCodec.parse(record.initialFen);
        Color side = FenCodec.parseSide(sideField(record.initialFen));
        this.difficulty = parseDifficulty(record.difficulty);
        this.initialFen = record.initialFen;
        this.result = record.result;
        this.board = parsed;
        this.playerColor = Color.RED;
        this.playerMoveLimit = 0;
        this.playerMoveCount = 0;
        this.solution = null;
        this.solutionIndex = 0;
        this.deviated = false;
        this.hintCount = 0;
        this.currentTurn = side;
        this.state = GameState.PLAYER_TURN;
        this.selectedPiece = null;
        this.validMoves = new ArrayList<>();
        this.moveHistory.clear();
        this.canUndo = false;
        resetHistory();

        for (MoveRecord mr : record.moves) {
            Piece piece = board.get(mr.fromRow, mr.fromCol);
            Move move = new Move(piece, mr.toRow, mr.toCol);
            move.execute(board);
            moveHistory.add(move);
            recordPositionAfterMove(move, side);
            side = side.opposite();
        }
        this.currentTurn = side;
        this.canUndo = !moveHistory.isEmpty();

        if (!GameRecord.RESULT_UNFINISHED.equals(record.result)) {
            this.state = GameState.GAME_OVER;
        } else if (currentTurn != playerColor) {
            this.state = GameState.AI_THINKING;
        } else {
            this.state = GameState.PLAYER_TURN;
        }

        notifyBoardChanged();
        notifySelection();
        if (state == GameState.AI_THINKING) {
            notifyStatus("AI思考中...");
            startAIThinking();
        } else if (state == GameState.GAME_OVER) {
            notifyStatus("游戏结束");
        } else {
            notifyStatus(currentTurn == Color.RED ? "红方回合" : "黑方回合");
        }
    }

    /** 从 FEN 载入局面并开始新对局；非法 FEN 抛出 IllegalArgumentException */
    public void loadPosition(String fen) {
        Board parsed = FenCodec.parse(fen);
        Color side = FenCodec.parseSide(sideField(fen));

        aiGeneration++;
        aiRunner.cancel();

        this.board = parsed;
        this.playerColor = Color.RED;
        this.playerMoveLimit = 0;
        this.playerMoveCount = 0;
        this.solution = null;
        this.solutionIndex = 0;
        this.deviated = false;
        this.hintCount = 0;
        this.initialFen = FenCodec.format(parsed, side);
        this.currentTurn = side;
        this.selectedPiece = null;
        this.validMoves = new ArrayList<>();
        this.moveHistory.clear();
        this.canUndo = false;
        this.result = GameRecord.RESULT_UNFINISHED;
        resetHistory();

        this.state = (side == playerColor) ? GameState.PLAYER_TURN : GameState.AI_THINKING;
        notifyBoardChanged();
        notifySelection();
        if (state == GameState.AI_THINKING) {
            notifyStatus("AI思考中...");
            startAIThinking();
        } else {
            notifyStatus("红方回合");
        }
    }

    private static String sideField(String fen) {
        String[] parts = fen.trim().split("\\s+");
        return parts.length > 1 ? parts[1] : "r";
    }

    private static Difficulty parseDifficulty(String name) {
        if ("EASY".equals(name)) return Difficulty.EASY;
        if ("HARD".equals(name) || "EXTERNAL".equals(name)) return Difficulty.HARD;
        return Difficulty.MEDIUM;
    }

    // === 残局闯关 ===

    /**
     * 从指定 FEN 开局，支持自定义玩家执方与玩家步数上限。
     *
     * @param fen            初始局面 FEN（轮走方字段决定先行方）
     * @param playerColor    玩家执方
     * @param difficulty     AI 难度
     * @param playerMoveLimit 玩家最多走子步数，<=0 表示不限
     */
    public void startFrom(String fen, Color playerColor, Difficulty difficulty, int playerMoveLimit) {
        Board parsed = FenCodec.parse(fen);
        Color side = FenCodec.parseSide(sideField(fen));

        aiGeneration++;
        aiRunner.cancel();

        this.playerColor = playerColor;
        this.difficulty = difficulty;
        this.board = parsed;
        this.initialFen = FenCodec.format(parsed, side);
        this.currentTurn = side;
        this.selectedPiece = null;
        this.validMoves = new ArrayList<>();
        this.moveHistory.clear();
        this.canUndo = false;
        this.result = GameRecord.RESULT_UNFINISHED;
        this.playerMoveLimit = Math.max(0, playerMoveLimit);
        this.playerMoveCount = 0;
        this.solution = null;
        this.solutionIndex = 0;
        this.deviated = false;
        this.hintCount = 0;
        resetHistory();

        this.state = (side == playerColor) ? GameState.PLAYER_TURN : GameState.AI_THINKING;
        notifyBoardChanged();
        notifySelection();
        if (state == GameState.AI_THINKING) {
            notifyStatus("AI思考中...");
            startAIThinking();
        } else {
            notifyStatus(side == Color.RED ? "红方回合" : "黑方回合");
        }
    }

    /** 设置内置解法序列（用于提示与偏离判定） */
    public void setPuzzleSolution(List<MoveRecord> solution) {
        this.solution = solution == null ? null : new ArrayList<>(solution);
        this.solutionIndex = 0;
        this.deviated = false;
    }

    private void trackSolution(Move move) {
        if (solution == null) return;
        if (!deviated && solutionIndex < solution.size()) {
            MoveRecord expected = solution.get(solutionIndex);
            if (expected.fromRow == move.fromRow && expected.fromCol == move.fromCol
                    && expected.toRow == move.toRow && expected.toCol == move.toCol) {
                solutionIndex++;
            } else {
                deviated = true;
            }
        } else {
            deviated = true;
        }
    }

    /**
     * 请求当前局面提示：未偏离时返回解法下一着，偏离时由引擎推荐着法。
     * 仅在玩家回合有效；每次调用提示次数 +1。
     */
    public PuzzleHint requestHint() {
        if (state != GameState.PLAYER_TURN || currentTurn != playerColor) return null;
        int fr, fc, tr, tc;
        boolean fromSolution;
        if (solution != null && !deviated && solutionIndex < solution.size()) {
            MoveRecord m = solution.get(solutionIndex);
            fr = m.fromRow;
            fc = m.fromCol;
            tr = m.toRow;
            tc = m.toCol;
            fromSolution = true;
        } else {
            AnalysisResult r = PositionAnalyzer.analyze(board, currentTurn, 3, 150);
            if (r == null || r.bestMove == null) return null;
            fr = r.bestMove.fromRow;
            fc = r.bestMove.fromCol;
            tr = r.bestMove.toRow;
            tc = r.bestMove.toCol;
            fromSolution = false;
        }
        hintCount++;
        return new PuzzleHint(fr, fc, tr, tc, fromSolution);
    }

    public int getPlayerMoveLimit() { return playerMoveLimit; }
    public int getPlayerMoveCount() { return playerMoveCount; }
    public int getHintCount()       { return hintCount; }
    public int getSolutionIndex()   { return solutionIndex; }
    public boolean isDeviated()     { return deviated; }

    public GameState getState()        { return state; }
    public Color getCurrentTurn()      { return currentTurn; }
    public Color getPlayerColor()      { return playerColor; }
    public Board getBoard()            { return board; }
    public Difficulty getDifficulty()  { return difficulty; }
    public Piece getSelectedPiece()    { return selectedPiece; }
    public List<Move> getValidMoves()  { return new ArrayList<>(validMoves); }
    /** 最近一步已走着法，无则返回 null */
    public Move getLastMove()          { return moveHistory.isEmpty() ? null : moveHistory.get(moveHistory.size() - 1); }
}
