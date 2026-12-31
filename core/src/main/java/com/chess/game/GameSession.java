package com.chess.game;

import com.chess.ai.ChessAI;
import com.chess.ai.Difficulty;
import com.chess.game.puzzle.Puzzle;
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

    // === 残局模式 ===
    private int playerMoveLimit = 0; // 0 表示不限
    private int playerMoveCount = 0;
    private boolean puzzleMode = false;
    private Puzzle puzzle;
    private List<Puzzle.PuzzleMove> solution = new ArrayList<>();
    private int solutionIndex = 0;
    private int solutionPlayerSlot = 0;
    private boolean solutionDeviated = false;
    private int hintCount = 0;
    private Move hintMove;
    private boolean puzzleSolved = false;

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

    /**
     * 从指定 FEN 开局，指定玩家执方与玩家步数上限；玩家执黑时 AI 执红先行。
     * 保留原构造器的标准开局行为。
     */
    public void startFrom(String fen, Color playerColor, Difficulty difficulty, int playerMoveLimit) {
        startFrom(fen, playerColor, difficulty, playerMoveLimit, null);
    }

    /** 以残局关卡开局 */
    public void startPuzzle(Puzzle puzzle, Difficulty difficulty) {
        if (puzzle == null) throw new IllegalArgumentException("关卡为空");
        startFrom(puzzle.fen, puzzle.playerColor, difficulty, puzzle.moveLimit, puzzle);
    }

    private void startFrom(String fen, Color playerColor, Difficulty difficulty,
                           int playerMoveLimit, Puzzle puzzle) {
        Board parsed = FenCodec.parse(fen);
        Color side = FenCodec.parseSide(sideField(fen));

        aiGeneration++;
        aiRunner.cancel();

        this.playerColor = playerColor == null ? Color.RED : playerColor;
        this.difficulty = difficulty == null ? Difficulty.MEDIUM : difficulty;
        this.playerMoveLimit = Math.max(0, playerMoveLimit);
        this.playerMoveCount = 0;
        this.puzzleMode = puzzle != null;
        this.puzzle = puzzle;
        this.solution = puzzle != null ? new ArrayList<>(puzzle.solution) : new ArrayList<>();
        this.solutionIndex = 0;
        this.solutionPlayerSlot = (puzzle != null && side == this.playerColor) ? 0 : 1;
        this.solutionDeviated = false;
        this.hintCount = 0;
        this.hintMove = null;
        this.puzzleSolved = false;

        this.board = parsed;
        this.initialFen = FenCodec.format(parsed, side);
        this.currentTurn = side;
        this.selectedPiece = null;
        this.validMoves = new ArrayList<>();
        this.moveHistory.clear();
        this.canUndo = false;
        this.result = GameRecord.RESULT_UNFINISHED;
        resetHistory();

        if (side != this.playerColor) {
            state = GameState.AI_THINKING;
        } else {
            state = GameState.PLAYER_TURN;
        }
        notifyBoardChanged();
        notifySelection();
        if (state == GameState.AI_THINKING) {
            notifyStatus("AI思考中...");
            startAIThinking();
        } else {
            notifyStatus(playerTurnStatus());
        }
    }

    private String playerTurnStatus() {
        return playerColor == Color.RED ? "红方回合" : "黑方回合";
    }

    private void clearPuzzleState() {
        playerColor = Color.RED;
        playerMoveLimit = 0;
        playerMoveCount = 0;
        puzzleMode = false;
        puzzle = null;
        solution = new ArrayList<>();
        solutionIndex = 0;
        solutionPlayerSlot = 0;
        solutionDeviated = false;
        hintCount = 0;
        hintMove = null;
        puzzleSolved = false;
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
        canUndo = !puzzleMode;
        hintMove = null;
        clearSelection();
        recordPositionAfterMove(move, currentTurn);
        if (puzzleMode) {
            playerMoveCount++;
            updateSolutionProgress(move);
        }
        notifyBoardChanged();

        if (checkGameOver()) return;
        if (checkAdjudication()) return;
        if (puzzleMode && playerMoveLimit > 0 && playerMoveCount >= playerMoveLimit) {
            failPuzzleByMoveLimit();
            return;
        }

        currentTurn = currentTurn.opposite();

        if (currentTurn == aiColor()) {
            notifyStatus("AI思考中...");
            startAIThinking();
        } else {
            notifyStatus(playerTurnStatus());
        }
    }

    private void updateSolutionProgress(Move move) {
        if (solutionDeviated) return;
        int idx = solutionPlayerSlot + 2 * solutionIndex;
        if (idx < solution.size()
                && solution.get(idx).matchesCoords(move.fromRow, move.fromCol, move.toRow, move.toCol)) {
            solutionIndex++;
        } else {
            solutionDeviated = true;
        }
    }

    private void failPuzzleByMoveLimit() {
        state = GameState.GAME_OVER;
        puzzleSolved = false;
        result = aiColor() == Color.RED ? GameRecord.RESULT_RED_WIN : GameRecord.RESULT_BLACK_WIN;
        if (listener != null) listener.onGameOver("步数已用完，闯关失败");
        notifyStatus("游戏结束");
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
            hintMove = null;
            recordPositionAfterMove(actualMove, currentTurn);
            notifyBoardChanged();

            if (!checkGameOver() && !checkAdjudication()) {
                currentTurn = currentTurn.opposite();
                state = GameState.PLAYER_TURN;
                notifyStatus(playerTurnStatus());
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
        if (puzzleMode) {
            puzzleSolved = (winner == playerColor);
            String msg = puzzleSolved ? "闯关成功！" : "闯关失败！";
            if (listener != null) listener.onGameOver(msg);
            return;
        }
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

    /** 玩家认输：仅在玩家回合且对局未结束时生效（残局模式不适用） */
    public void resign() {
        if (puzzleMode) return;
        if (state != GameState.PLAYER_TURN || currentTurn != playerColor) return;
        result = playerColor == Color.RED ? GameRecord.RESULT_BLACK_WIN : GameRecord.RESULT_RED_WIN;
        endGame("你已认输，AI 获胜！");
    }

    /** 双方同意和棋：仅在玩家回合且对局未结束时生效（残局模式不适用） */
    public void agreeDraw() {
        if (puzzleMode) return;
        if (state != GameState.PLAYER_TURN || currentTurn != playerColor) return;
        result = GameRecord.RESULT_DRAW;
        endGame("双方同意和棋！");
    }

    public void restart(Difficulty difficulty) {
        if (puzzleMode && puzzle != null) {
            startPuzzle(puzzle, difficulty == null ? this.difficulty : difficulty);
            return;
        }
        aiGeneration++;
        aiRunner.cancel();
        this.difficulty = difficulty;
        clearPuzzleState();
        this.board = new Board();
        this.board.init();
        this.state = GameState.PLAYER_TURN;
        this.currentTurn = Color.RED;
        this.selectedPiece = null;
        this.validMoves = new ArrayList<>();
        this.moveHistory.clear();
        this.canUndo = false;
        this.initialFen = FenCodec.format(board, Color.RED);
        this.result = GameRecord.RESULT_UNFINISHED;
        resetHistory();
        notifyBoardChanged();
        notifySelection();
        notifyStatus(playerTurnStatus());
    }

    /** 悔棋：撤销 AI 的步和玩家的步，回到玩家走子前（残局模式请使用重来） */
    public void undoMove() {
        if (puzzleMode) return;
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
        state = GameState.PLAYER_TURN;
        currentTurn = playerColor;
        selectedPiece = null;
        validMoves = new ArrayList<>();
        notifyBoardChanged();
        notifySelection();
        notifyStatus(playerTurnStatus());
    }

    public boolean canUndo() {
        return !puzzleMode && canUndo && !moveHistory.isEmpty()
                && state != GameState.AI_THINKING && state != GameState.GAME_OVER;
    }

    // === 残局提示与星级 ===

    /**
     * 请求提示：未偏离解法时返回下一着解法；偏离或解法着法不合法时回退到引擎推荐着法。
     * 每次成功提示使提示次数 +1，并记录供界面高亮。
     */
    public Move requestHint() {
        if (state != GameState.PLAYER_TURN || currentTurn != playerColor) return null;
        Move move = null;
        if (puzzleMode && !solutionDeviated) {
            int idx = solutionPlayerSlot + 2 * solutionIndex;
            if (idx < solution.size()) {
                Puzzle.PuzzleMove pm = solution.get(idx);
                Piece p = board.get(pm.fromRow, pm.fromCol);
                if (p != null && p.color == playerColor) {
                    List<Move> legal = MoveValidator.filterMovesCausingOwnCheck(
                            board, MoveValidator.getLegalMoves(board, p));
                    for (Move m : legal) {
                        if (m.toRow == pm.toRow && m.toCol == pm.toCol) {
                            move = m;
                            break;
                        }
                    }
                }
            }
        }
        if (move == null) {
            try {
                ChessAI ai = new ChessAI(3);
                ai.setSoftTimeLimitMs(400);
                Move engineMove = ai.getBestMove(board.copy(), playerColor);
                if (engineMove != null) {
                    move = findMoveByCoords(engineMove.fromRow, engineMove.fromCol,
                            engineMove.toRow, engineMove.toCol);
                }
            } catch (Exception ignored) {
            }
        }
        if (move != null) {
            hintCount++;
            hintMove = move;
            notifyBoardChanged();
        }
        return move;
    }

    /** 通关星级：0 未通关；无提示 3 星，1 次提示 2 星，其余 1 星 */
    public int getStars() {
        if (!puzzleMode || !puzzleSolved) return 0;
        if (hintCount == 0) return 3;
        if (hintCount == 1) return 2;
        return 1;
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
        clearPuzzleState();
        this.difficulty = parseDifficulty(record.difficulty);
        this.initialFen = record.initialFen;
        this.result = record.result;
        this.board = parsed;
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
        clearPuzzleState();

        this.board = parsed;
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
            notifyStatus(playerTurnStatus());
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

    public GameState getState()        { return state; }
    public Color getCurrentTurn()      { return currentTurn; }
    public Color getPlayerColor()      { return playerColor; }
    public Board getBoard()            { return board; }
    public Difficulty getDifficulty()  { return difficulty; }
    public Piece getSelectedPiece()    { return selectedPiece; }
    public List<Move> getValidMoves()  { return new ArrayList<>(validMoves); }
    /** 最近一步已走着法，无则返回 null */
    public Move getLastMove()          { return moveHistory.isEmpty() ? null : moveHistory.get(moveHistory.size() - 1); }

    public boolean isPuzzleMode()      { return puzzleMode; }
    public Puzzle getPuzzle()          { return puzzle; }
    public int getPlayerMoveLimit()    { return playerMoveLimit; }
    public int getPlayerMoveCount()    { return playerMoveCount; }
    public int getHintCount()          { return hintCount; }
    public Move getHintMove()          { return hintMove; }
    public boolean isPuzzleSolved()    { return puzzleSolved; }
    public boolean isSolutionDeviated(){ return solutionDeviated; }
    public int getSolutionIndex()      { return solutionIndex; }
}
