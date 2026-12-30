package com.chess.game;

import com.chess.ai.Difficulty;
import com.chess.model.*;
import com.chess.pieces.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GameSessionTest {

    static class FakeAiRunner implements AiRunner {
        int requests = 0;
        boolean cancelled = false;
        Color requestedColor;
        MoveCallback callback;

        @Override
        public void requestMove(Board boardCopy, Color color, Difficulty difficulty, MoveCallback callback) {
            requests++;
            this.requestedColor = color;
            this.callback = callback;
        }

        @Override
        public void cancel() {
            cancelled = true;
            callback = null;
        }

        void respond(Board board, int fromRow, int fromCol, int toRow, int toCol) {
            callback.onMove(new Move(board.get(fromRow, fromCol), toRow, toCol));
        }
    }

    static class RecordingListener implements GameListener {
        final List<String> gameOverMessages = new ArrayList<>();
        String lastStatus;
        int boardChanges = 0;

        @Override public void onBoardChanged() { boardChanges++; }
        @Override public void onSelectionChanged(Piece selected, List<Move> validMoves) {}
        @Override public void onStatusChanged(String status) { lastStatus = status; }
        @Override public void onGameOver(String message) { gameOverMessages.add(message); }
    }

    private FakeAiRunner runner;
    private RecordingListener listener;
    private GameSession session;

    private void init() {
        runner = new FakeAiRunner();
        listener = new RecordingListener();
        session = new GameSession(runner, Difficulty.EASY);
        session.setListener(listener);
    }

    private void clearBoard(Board b) {
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                b.set(r, c, null);
            }
        }
    }

    private void playerMove(int fr, int fc, int tr, int tc) {
        session.onCellClick(fr, fc);
        session.onCellClick(tr, tc);
    }

    private void setupSparseBoard() {
        Board b = session.getBoard();
        clearBoard(b);
        b.set(9, 3, new King(Color.RED, 9, 3));
        b.set(0, 5, new King(Color.BLACK, 0, 5));
        b.set(9, 0, new Chariot(Color.RED, 9, 0));
        b.set(9, 8, new Chariot(Color.RED, 9, 8));
        b.set(0, 0, new Chariot(Color.BLACK, 0, 0));
        b.set(0, 8, new Chariot(Color.BLACK, 0, 8));
    }

    @Test
    void initialState() {
        init();
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(Color.RED, session.getCurrentTurn());
        assertNotNull(session.getBoard().get(7, 1));
        assertTrue(session.getBoard().get(7, 1) instanceof Cannon);
    }

    @Test
    void selectAndMoveTriggersAi() {
        init();
        session.onCellClick(7, 1);
        assertNotNull(session.getSelectedPiece());
        assertFalse(session.getValidMoves().isEmpty());

        session.onCellClick(4, 1); // 红炮进三
        assertEquals(GameState.AI_THINKING, session.getState());
        assertEquals(Color.BLACK, session.getCurrentTurn());
        assertEquals(1, runner.requests);
        assertEquals(Color.BLACK, runner.requestedColor);
        assertNull(session.getBoard().get(7, 1));
        assertNotNull(session.getBoard().get(4, 1));

        runner.respond(session.getBoard(), 0, 1, 2, 2); // 黑马跳出
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(Color.RED, session.getCurrentTurn());
        assertNull(session.getBoard().get(0, 1));
        assertNotNull(session.getBoard().get(2, 2));
    }

    @Test
    void undoRestoresBoardAndTurn() {
        init();
        playerMove(7, 1, 4, 1);
        runner.respond(session.getBoard(), 0, 1, 2, 2);
        assertTrue(session.canUndo());

        session.undoMove();
        assertFalse(session.canUndo());
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(Color.RED, session.getCurrentTurn());
        assertNotNull(session.getBoard().get(7, 1));
        assertNull(session.getBoard().get(4, 1));
        assertNotNull(session.getBoard().get(0, 1));
        assertNull(session.getBoard().get(2, 2));
    }

    @Test
    void restartResetsBoardAndHistory() {
        init();
        playerMove(7, 1, 4, 1);
        runner.respond(session.getBoard(), 0, 1, 2, 2);

        session.restart(Difficulty.HARD);
        assertEquals(Difficulty.HARD, session.getDifficulty());
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(Color.RED, session.getCurrentTurn());
        assertNotNull(session.getBoard().get(7, 1));
        assertNotNull(session.getBoard().get(0, 1));
        assertNull(session.getBoard().get(4, 1));
        assertNull(session.getBoard().get(2, 2));
        assertFalse(session.canUndo());
        assertTrue(runner.cancelled);
    }

    @Test
    void stalemateIsLossForSideWithNoMoves() {
        init();
        Board b = session.getBoard();
        clearBoard(b);
        b.set(9, 3, new King(Color.RED, 9, 3));
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(2, 3, new Chariot(Color.RED, 2, 3)); // 控制 (0,3)
        b.set(2, 5, new Chariot(Color.RED, 2, 5)); // 控制 (0,5)
        b.set(1, 0, new Chariot(Color.RED, 1, 0)); // 控制 (1,4)
        b.set(2, 8, new Chariot(Color.RED, 2, 8));

        // 红方走闲棋后黑方未被将军但无合法着法 → 困毙判负
        playerMove(2, 8, 2, 7);
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(List.of("恭喜！你赢了！"), listener.gameOverMessages);
        assertEquals("游戏结束", listener.lastStatus);
    }

    @Test
    void threefoldRepetitionIsDraw() {
        init();
        int maxPlies = 12;
        int ply = 0;
        while (session.getState() != GameState.GAME_OVER && ply < maxPlies) {
            if (session.getCurrentTurn() == Color.RED) {
                if (session.getBoard().get(9, 1) != null) {
                    playerMove(9, 1, 7, 2);
                } else {
                    playerMove(7, 2, 9, 1);
                }
            } else {
                if (session.getBoard().get(0, 1) != null) {
                    runner.respond(session.getBoard(), 0, 1, 2, 2);
                } else {
                    runner.respond(session.getBoard(), 2, 2, 0, 1);
                }
            }
            ply++;
        }
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(List.of("三次重复局面，和棋！"), listener.gameOverMessages);
        assertEquals(8, ply);
    }

    @Test
    void perpetualCheckIsLoss() {
        init();
        Board b = session.getBoard();
        clearBoard(b);
        b.set(9, 5, new King(Color.RED, 9, 5));
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(1, 3, new Chariot(Color.RED, 1, 3));

        int maxPlies = 20;
        int ply = 0;
        while (session.getState() != GameState.GAME_OVER && ply < maxPlies) {
            if (session.getCurrentTurn() == Color.RED) {
                if (b.get(1, 3) != null) {
                    playerMove(1, 3, 1, 4);
                } else {
                    playerMove(1, 4, 1, 3);
                }
            } else {
                if (b.get(0, 4) != null) {
                    runner.respond(b, 0, 4, 0, 3);
                } else {
                    runner.respond(b, 0, 3, 0, 4);
                }
            }
            ply++;
        }
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(List.of("长将判负！"), listener.gameOverMessages);
    }

    @Test
    void sixtyMoveNaturalLimitIsDraw() {
        init();
        setupSparseBoard();
        List<Long> seen = new ArrayList<>();
        seen.add(PositionKey.compute(session.getBoard(), Color.RED));

        int ply = 0;
        while (session.getState() != GameState.GAME_OVER && ply < 140) {
            playFreshMove(seen);
            ply++;
        }
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(List.of("60 回合自然限着，和棋！"), listener.gameOverMessages);
        assertEquals(120, ply);
    }

    @Test
    void undoRollsBackHalfMoveClock() {
        init();
        setupSparseBoard();
        List<Long> seen = new ArrayList<>();
        seen.add(PositionKey.compute(session.getBoard(), Color.RED));

        for (int i = 0; i < 118; i++) {
            playFreshMove(seen);
        }
        assertEquals(GameState.PLAYER_TURN, session.getState());

        session.undoMove();
        seen.remove(seen.size() - 1);
        seen.remove(seen.size() - 1);

        for (int i = 0; i < 3; i++) {
            playFreshMove(seen);
        }
        assertNotEquals(GameState.GAME_OVER, session.getState());

        playFreshMove(seen);
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(List.of("60 回合自然限着，和棋！"), listener.gameOverMessages);
    }

    @Test
    void resignEndsGame() {
        init();
        session.resign();
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(List.of("你已认输，AI 获胜！"), listener.gameOverMessages);
        assertEquals("游戏结束", listener.lastStatus);
    }

    @Test
    void agreeDrawEndsGame() {
        init();
        session.agreeDraw();
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(List.of("双方同意和棋！"), listener.gameOverMessages);
    }

    @Test
    void resignAndDrawIgnoredOutsidePlayerTurn() {
        init();
        playerMove(7, 1, 4, 1); // 进入 AI 回合
        assertEquals(GameState.AI_THINKING, session.getState());
        session.resign();
        session.agreeDraw();
        assertEquals(GameState.AI_THINKING, session.getState());
        assertTrue(listener.gameOverMessages.isEmpty());

        // 已结束后再次调用不应重复触发
        session.restart(Difficulty.EASY);
        session.resign();
        int count = listener.gameOverMessages.size();
        session.agreeDraw();
        assertEquals(count, listener.gameOverMessages.size());
    }

    // === 自然限着测试辅助：选择不吃子、不吃兵、不重复的合法着法 ===

    private void playFreshMove(List<Long> seen) {
        Color mover = session.getCurrentTurn();
        Move move = findFreshMove(mover, seen);
        assertNotNull(move, "找不到不重复的合法着法");

        Board board = session.getBoard();
        move.execute(board);
        long nextKey = PositionKey.compute(board, mover.opposite());
        move.undo(board);

        if (mover == Color.RED) {
            playerMove(move.fromRow, move.fromCol, move.toRow, move.toCol);
        } else {
            runner.respond(board, move.fromRow, move.fromCol, move.toRow, move.toCol);
        }
        seen.add(nextKey);
    }

    private Move findFreshMove(Color color, List<Long> seen) {
        Board board = session.getBoard();
        Move fallback = null;
        for (Move m : MoveValidator.getAllLegalMoves(board, color)) {
            if (board.get(m.toRow, m.toCol) != null) continue; // 不吃子
            if (m.piece.type == PieceType.PAWN) continue;

            m.execute(board);
            long key = PositionKey.compute(board, color.opposite());
            boolean givesCheck = MoveValidator.isCheck(board, color.opposite());
            boolean opponentHasMove = !MoveValidator.getAllLegalMoves(board, color.opposite()).isEmpty();
            m.undo(board);

            if (!opponentHasMove) continue;
            if (!seen.contains(key)) {
                if (!givesCheck) return m;
                if (fallback == null) fallback = m;
            }
        }
        return fallback;
    }
}
