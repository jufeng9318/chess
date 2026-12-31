package com.chess.game;

import com.chess.ai.Difficulty;
import com.chess.game.puzzle.Puzzle;
import com.chess.game.puzzle.PuzzleCodec;
import com.chess.model.*;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PuzzleSessionTest {

    static class FakeRunner implements AiRunner {
        int requests = 0;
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
            callback = null;
        }

        void respond(Board board, int fr, int fc, int tr, int tc) {
            callback.onMove(new Move(board.get(fr, fc), tr, tc));
        }
    }

    static class RecordingListener implements GameListener {
        final List<String> gameOverMessages = new ArrayList<>();
        String lastStatus;

        @Override public void onBoardChanged() {}
        @Override public void onSelectionChanged(Piece selected, List<Move> validMoves) {}
        @Override public void onStatusChanged(String status) { lastStatus = status; }
        @Override public void onGameOver(String message) { gameOverMessages.add(message); }
    }

    private static final String PUZZLE_002_FEN = "3pkp3/8R/4P4/9/9/9/9/9/9/5K3 r - 0 1";
    private static final String PUZZLE_001_FEN = "4k4/9/8R/R8/9/9/9/9/9/3K5 r - 0 1";
    private static final String STANDARD_FEN =
            "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR r - 0 1";

    private static Puzzle puzzleById(String id) throws Exception {
        String text;
        try (var in = PuzzleSessionTest.class.getResourceAsStream("/puzzles/classic.txt")) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (Puzzle p : PuzzleCodec.parse(text)) {
            if (p.id.equals(id)) return p;
        }
        throw new AssertionError("缺少关卡 " + id);
    }

    @Test
    void defaultConstructorBehaviorUnchanged() {
        FakeRunner runner = new FakeRunner();
        GameSession session = new GameSession(runner, Difficulty.EASY);
        assertEquals(Color.RED, session.getPlayerColor());
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(0, session.getPlayerMoveLimit());
        assertEquals(0, session.getPlayerMoveCount());
    }

    @Test
    void playerBlackAiMovesFirst() {
        FakeRunner runner = new FakeRunner();
        GameSession session = new GameSession(runner, Difficulty.EASY);
        RecordingListener listener = new RecordingListener();
        session.setListener(listener);

        session.startFrom(STANDARD_FEN, Color.BLACK, Difficulty.EASY, 0);
        assertEquals(GameState.AI_THINKING, session.getState());
        assertEquals(Color.RED, session.getCurrentTurn());
        assertEquals(1, runner.requests);
        assertEquals(Color.RED, runner.requestedColor);

        // AI 红方走马
        runner.respond(session.getBoard(), 9, 7, 7, 6);
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(Color.BLACK, session.getCurrentTurn());
        assertEquals("黑方回合", listener.lastStatus);

        // 玩家执黑走马
        session.onCellClick(0, 7);
        session.onCellClick(2, 6);
        assertEquals(GameState.AI_THINKING, session.getState());
        assertEquals(Color.BLACK, session.getPlayerColor());
        assertEquals(1, session.getPlayerMoveCount());
        assertEquals(2, runner.requests);
        assertEquals(Color.RED, runner.requestedColor);
    }

    @Test
    void moveLimitReachedIsFailure() {
        FakeRunner runner = new FakeRunner();
        GameSession session = new GameSession(runner, Difficulty.EASY);
        RecordingListener listener = new RecordingListener();
        session.setListener(listener);

        session.startFrom(PUZZLE_002_FEN, Color.RED, Difficulty.EASY, 1);
        assertEquals(GameState.PLAYER_TURN, session.getState());

        // 走一步非将死着法，步数用尽
        session.onCellClick(1, 0);
        session.onCellClick(1, 1);
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(1, session.getPlayerMoveCount());
        assertEquals(List.of("步数已用完，闯关失败"), listener.gameOverMessages);
    }

    @Test
    void puzzleMateIsSuccessAndTracksSolution() throws Exception {
        Puzzle puzzle = puzzleById("002");
        FakeRunner runner = new FakeRunner();
        GameSession session = new GameSession(runner, Difficulty.EASY);
        RecordingListener listener = new RecordingListener();
        session.setListener(listener);

        session.startFrom(puzzle.fen, puzzle.player, Difficulty.EASY, puzzle.moveLimit);
        session.setPuzzleSolution(puzzle.solution);

        session.onCellClick(1, 0);
        session.onCellClick(1, 4);
        assertEquals(GameState.GAME_OVER, session.getState());
        assertEquals(GameRecord.RESULT_RED_WIN, session.getResult());
        assertEquals(1, session.getPlayerMoveCount());
        assertEquals(1, session.getSolutionIndex());
        assertFalse(session.isDeviated());
        assertEquals(1, listener.gameOverMessages.size());
        assertEquals("恭喜！你赢了！", listener.gameOverMessages.get(0));
    }

    @Test
    void hintFollowsSolutionThenFallsBackToEngineAfterDeviation() throws Exception {
        Puzzle puzzle = puzzleById("001");
        FakeRunner runner = new FakeRunner();
        GameSession session = new GameSession(runner, Difficulty.EASY);
        session.setListener(new RecordingListener());
        session.startFrom(puzzle.fen, puzzle.player, Difficulty.EASY, puzzle.moveLimit);
        session.setPuzzleSolution(puzzle.solution);

        // 未偏离：提示解法第一步
        PuzzleHint hint = session.requestHint();
        assertNotNull(hint);
        assertTrue(hint.fromSolution);
        assertEquals(2, hint.fromRow);
        assertEquals(0, hint.fromCol);
        assertEquals(2, hint.toRow);
        assertEquals(4, hint.toCol);
        assertEquals(1, session.getHintCount());

        // 按解法走：红车平中，AI 将左移
        session.onCellClick(2, 0);
        session.onCellClick(2, 4);
        runner.respond(session.getBoard(), 0, 4, 0, 3);
        assertEquals(2, session.getSolutionIndex());
        assertFalse(session.isDeviated());

        PuzzleHint hint2 = session.requestHint();
        assertNotNull(hint2);
        assertTrue(hint2.fromSolution);
        assertEquals(3, hint2.fromRow);
        assertEquals(8, hint2.fromCol);
        assertEquals(3, hint2.toRow);
        assertEquals(3, hint2.toCol);
        assertEquals(2, session.getHintCount());

        // 新开一局并偏离解法
        FakeRunner runner2 = new FakeRunner();
        GameSession deviated = new GameSession(runner2, Difficulty.EASY);
        deviated.setListener(new RecordingListener());
        deviated.startFrom(puzzle.fen, puzzle.player, Difficulty.EASY, puzzle.moveLimit);
        deviated.setPuzzleSolution(puzzle.solution);

        deviated.onCellClick(2, 0);
        deviated.onCellClick(2, 1); // 偏离
        assertTrue(deviated.isDeviated());
        assertEquals(0, deviated.getSolutionIndex());
        runner2.respond(deviated.getBoard(), 0, 4, 0, 3);

        PuzzleHint engineHint = deviated.requestHint();
        assertNotNull(engineHint);
        assertFalse(engineHint.fromSolution);
        assertEquals(1, deviated.getHintCount());
        // 引擎推荐着法应在当前局面合法
        Board b = deviated.getBoard();
        Piece piece = b.get(engineHint.fromRow, engineHint.fromCol);
        assertNotNull(piece);
        assertEquals(deviated.getPlayerColor(), piece.color);
        boolean legal = false;
        for (Move m : MoveValidator.getAllLegalMoves(b, deviated.getPlayerColor())) {
            if (m.fromRow == engineHint.fromRow && m.fromCol == engineHint.fromCol
                    && m.toRow == engineHint.toRow && m.toCol == engineHint.toCol) {
                legal = true;
                break;
            }
        }
        assertTrue(legal, "引擎提示应为合法着法");
    }
}
