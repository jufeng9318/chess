package com.chess.game;

import com.chess.ai.Difficulty;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GameRecordTest {

    private static class FakeRunner implements AiRunner {
        MoveCallback callback;

        @Override
        public void requestMove(Board boardCopy, Color color, Difficulty difficulty, MoveCallback callback) {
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

    private GameSession playTwoMoves(FakeRunner runner) {
        GameSession session = new GameSession(runner, Difficulty.EASY);
        session.onCellClick(7, 1);
        session.onCellClick(7, 4);
        runner.respond(session.getBoard(), 0, 1, 2, 2);
        return session;
    }

    @Test
    void exportAndRoundTrip() {
        FakeRunner runner = new FakeRunner();
        GameSession session = playTwoMoves(runner);
        GameRecord record = session.exportRecord();

        assertEquals(GameRecord.VERSION, record.version);
        assertEquals(Difficulty.EASY.name(), record.difficulty);
        assertEquals(GameRecord.RESULT_UNFINISHED, record.result);
        assertEquals(2, record.moves.size());
        assertEquals("炮二平五", record.moves.get(0).notation);
        assertEquals("马2进3", record.moves.get(1).notation);

        String json = record.toJson();
        GameRecord parsed = GameRecord.fromJson(json);
        assertEquals(record.initialFen, parsed.initialFen);
        assertEquals(2, parsed.moves.size());
        assertEquals("炮二平五", parsed.moves.get(0).notation);

        Board at2 = parsed.boardAtPly(2);
        assertEquals(session.getBoard().get(7, 4).getChar(), at2.get(7, 4).getChar());
        assertEquals(session.getBoard().get(2, 2).getChar(), at2.get(2, 2).getChar());
        assertEquals(Color.RED, parsed.sideAtPly(2));
        assertEquals(Color.BLACK, parsed.sideAtPly(1));
    }

    @Test
    void loadRecordRestoresSession() {
        FakeRunner runner = new FakeRunner();
        GameSession source = playTwoMoves(runner);
        GameRecord record = source.exportRecord();

        FakeRunner runner2 = new FakeRunner();
        GameSession target = new GameSession(runner2, Difficulty.HARD);
        target.loadRecord(record);

        assertEquals(GameState.PLAYER_TURN, target.getState());
        assertEquals(Color.RED, target.getCurrentTurn());
        assertEquals(Difficulty.EASY, target.getDifficulty());
        assertEquals(2, target.getMoveHistory().size());
        assertEquals(GameRecord.RESULT_UNFINISHED, target.getResult());
        assertEquals(source.getBoard().get(7, 4).getChar(), target.getBoard().get(7, 4).getChar());
        assertEquals(source.getBoard().get(2, 2).getChar(), target.getBoard().get(2, 2).getChar());
        // 载入后可继续悔棋
        target.undoMove();
        assertEquals(0, target.getMoveHistory().size());
        assertNull(target.getBoard().get(7, 4));
    }

    @Test
    void invalidFenRejectedWithoutChangingSession() {
        FakeRunner runner = new FakeRunner();
        GameSession session = playTwoMoves(runner);
        String beforeFen = session.exportRecord().initialFen;
        int beforeMoves = session.getMoveHistory().size();

        GameRecord bad = new GameRecord();
        bad.initialFen = "invalid fen";
        bad.moves = List.of(new MoveRecord(7, 1, 7, 4, "炮二平五", null));

        assertThrows(IllegalArgumentException.class, () -> session.loadRecord(bad));
        assertEquals(beforeFen, session.exportRecord().initialFen);
        assertEquals(beforeMoves, session.getMoveHistory().size());

        String json = "{\"version\":\"1\",\"initialFen\":\"bad\",\"moves\":[]}";
        assertThrows(IllegalArgumentException.class, () -> GameRecord.fromJson(json));
    }

    @Test
    void illegalMoveRejected() {
        GameRecord bad = new GameRecord();
        Board board = new Board();
        board.init();
        bad.initialFen = com.chess.model.FenCodec.format(board, Color.RED);
        bad.moves = List.of(new MoveRecord(9, 0, 9, 5, "车一平六", null));
        assertThrows(IllegalArgumentException.class, bad::validate);
        assertThrows(IllegalArgumentException.class, () -> GameRecord.fromJson(bad.toJson()));
    }

    @Test
    void resultAndDifficultyPreserved() {
        FakeRunner runner = new FakeRunner();
        GameSession session = playTwoMoves(runner);
        session.resign();
        GameRecord record = session.exportRecord();
        assertEquals(GameRecord.RESULT_BLACK_WIN, record.result);
        GameRecord parsed = GameRecord.fromJson(record.toJson());
        assertEquals(GameRecord.RESULT_BLACK_WIN, parsed.result);
        assertEquals(Difficulty.EASY.name(), parsed.difficulty);
    }

    @Test
    void loadPositionStartsNewGameFromFen() {
        FakeRunner runner = new FakeRunner();
        GameSession session = new GameSession(runner, Difficulty.MEDIUM);
        session.loadPosition("rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR r - 0 1");
        assertEquals(GameState.PLAYER_TURN, session.getState());
        assertEquals(Color.RED, session.getCurrentTurn());
        assertEquals(0, session.getMoveHistory().size());
        assertThrows(IllegalArgumentException.class, () -> session.loadPosition("bad fen"));
    }
}
