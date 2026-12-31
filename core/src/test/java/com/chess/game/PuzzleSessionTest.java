package com.chess.game;

import com.chess.ai.Difficulty;
import com.chess.game.puzzle.Puzzle;
import com.chess.game.puzzle.PuzzleLibrary;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.Piece;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PuzzleSessionTest {

    static class FakeAiRunner implements AiRunner {
        int requests = 0;
        Color requestedColor;
        MoveCallback callback;

        @Override
        public void requestMove(Board boardCopy, Color color, Difficulty difficulty, MoveCallback callback) {
            requests++;
            requestedColor = color;
            this.callback = callback;
        }

        @Override
        public void cancel() {
            callback = null;
        }

        void respond(Board board, int fr, int fc, int tr, int tc) {
            callback.onMove(new Move(board.get(fr, fc), tr, tc));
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

    private void playerMove(int fr, int fc, int tr, int tc) {
        session.onCellClick(fr, fc);
        session.onCellClick(tr, tc);
    }

    private Puzzle puzzle(String id) {
        return PuzzleLibrary.loadDefault().byId(id);
    }

    @Test
    void startFromBlackPlayerAiMovesFirst() {
        init();
        Puzzle p = puzzle("006");
        session.startFrom(p.fen, Color.BLACK, Difficulty.EASY, 2);
        assertEquals(GameState.AI_THINKING, session.getState());
        assertEquals(1, runner.requests);
        assertEquals(Color.RED, runner.requestedColor);

        runner.respond(session.getBoard(), 9, 3, 9, 4);
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(Color.BLACK, session.getCurrentTurn());
        assertEquals("黑方回合", listener.lastStatus);
    }

    @Test
    void blackPuzzleSolvedByPlayer() {
        init();
        session.startPuzzle(puzzle("006"), Difficulty.EASY);
        assertEquals(GameState.AI_THINKING, session.getState());
        runner.respond(session.getBoard(), 9, 3, 9, 4);
        assertEquals(GameState.PLAYER_TURN, session.getState());

        playerMove(7, 3, 9, 3);
        assertEquals(GameState.GAME_OVER, session.getState());
        assertTrue(session.isPuzzleSolved());
        assertEquals(List.of("闯关成功！"), listener.gameOverMessages);
        assertEquals(1, session.getPlayerMoveCount());
        assertEquals(3, session.getStars());
    }

    @Test
    void moveLimitReachedFailsPuzzle() {
        init();
        Puzzle base = puzzle("001");
        Puzzle limited = new Puzzle("limit-test", base.title, base.source, base.fen,
                Color.RED, 1, base.solution, base.hint, Difficulty.EASY);
        session.startPuzzle(limited, Difficulty.EASY);
        assertEquals(GameState.PLAYER_TURN, session.getState());

        // 这一步是将军但不是将杀，步数达到上限 1 → 闯关失败
        playerMove(2, 3, 2, 4);
        assertEquals(GameState.GAME_OVER, session.getState());
        assertFalse(session.isPuzzleSolved());
        assertEquals(List.of("步数已用完，闯关失败"), listener.gameOverMessages);
        assertEquals(1, session.getPlayerMoveCount());
    }

    @Test
    void hintFollowsSolutionAndAffectsStars() {
        init();
        session.startPuzzle(puzzle("002"), Difficulty.EASY);
        Move hint = session.requestHint();
        assertNotNull(hint);
        assertEquals(1, hint.fromRow);
        assertEquals(0, hint.fromCol);
        assertEquals(0, hint.toRow);
        assertEquals(0, hint.toCol);
        assertEquals(1, session.getHintCount());
        assertNotNull(session.getHintMove());

        playerMove(1, 0, 0, 0);
        assertEquals(GameState.GAME_OVER, session.getState());
        assertTrue(session.isPuzzleSolved());
        assertEquals(List.of("闯关成功！"), listener.gameOverMessages);
        assertEquals(2, session.getStars());
    }

    @Test
    void solveWithoutHintGivesThreeStars() {
        init();
        session.startPuzzle(puzzle("002"), Difficulty.EASY);
        playerMove(1, 0, 0, 0);
        assertTrue(session.isPuzzleSolved());
        assertEquals(3, session.getStars());
    }

    @Test
    void hintFallsBackToEngineAfterDeviation() {
        init();
        session.startPuzzle(puzzle("002"), Difficulty.EASY);
        playerMove(9, 5, 8, 5); // 偏离解法
        assertTrue(session.isSolutionDeviated());
        assertEquals(GameState.AI_THINKING, session.getState());
        runner.respond(session.getBoard(), 4, 0, 5, 0); // 黑卒前进
        assertEquals(GameState.PLAYER_TURN, session.getState());

        Move hint = session.requestHint();
        assertNotNull(hint);
        assertEquals(1, session.getHintCount());
        assertNotNull(session.getHintMove());
    }

    @Test
    void restartPuzzleResetsCountsAndBoard() {
        init();
        session.startPuzzle(puzzle("002"), Difficulty.EASY);
        session.requestHint();
        playerMove(1, 0, 0, 0);
        assertTrue(session.isPuzzleSolved());

        session.restart(Difficulty.EASY);
        assertTrue(session.isPuzzleMode());
        assertEquals("002", session.getPuzzle().id);
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(0, session.getPlayerMoveCount());
        assertEquals(0, session.getHintCount());
        assertFalse(session.isPuzzleSolved());
        assertFalse(session.isSolutionDeviated());
        assertEquals(0, session.getStars());
        assertNotNull(session.getBoard().get(1, 0));
        assertNull(session.getBoard().get(0, 0));
        assertFalse(session.canUndo());
    }
}
