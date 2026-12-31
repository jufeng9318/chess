package com.chess.ai;

import com.chess.model.*;
import com.chess.pieces.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChessAITest {

    /** 黑方无合法着法但未被将军（困毙） */
    private Board stalemateBoard() {
        Board b = new Board();
        b.set(9, 3, new King(Color.RED, 9, 3));
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(2, 3, new Chariot(Color.RED, 2, 3));
        b.set(2, 5, new Chariot(Color.RED, 2, 5));
        b.set(1, 0, new Chariot(Color.RED, 1, 0));
        return b;
    }

    @Test
    void stalemateScoresAsLossNotDraw() {
        Board b = stalemateBoard();
        assertEquals(false, MoveValidator.isCheck(b, Color.BLACK));
        assertEquals(0, MoveValidator.getAllLegalMoves(b, Color.BLACK).size());

        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.beginSearch();
        int score = ai.alphaBeta(b, 2, -1000000, 1000000, Color.BLACK, 1);
        assertEquals(-(90000 + 1 * 50), score);
    }

    @Test
    void mateScoreGrowsWithPly() {
        Board b = stalemateBoard();
        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.beginSearch();
        int shallow = ai.alphaBeta(b, 2, -1000000, 1000000, Color.BLACK, 1);
        int deep = ai.alphaBeta(b, 2, -1000000, 1000000, Color.BLACK, 4);
        assertEquals(-(90000 + 4 * 50), deep);
        assertEquals(true, deep < shallow);
    }

    @Test
    void killerMoveSortedBeforeNormalNonCaptures() {
        Board b = new Board();
        b.init();
        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.beginSearch();
        List<Move> moves = MoveValidator.getAllLegalMoves(b, Color.RED);
        Move killer = null;
        for (Move m : moves) {
            if (m.captured == null) {
                killer = m;
                break;
            }
        }
        assertNotNull(killer);
        ai.recordKiller(killer, 3);

        List<Move> fresh = MoveValidator.getAllLegalMoves(b, Color.RED);
        ai.sortMoves(fresh, Color.RED, 3);
        int killerIdx = -1;
        int firstOtherNonCapture = -1;
        for (int i = 0; i < fresh.size(); i++) {
            Move m = fresh.get(i);
            if (m.equals(killer)) killerIdx = i;
            else if (m.captured == null && firstOtherNonCapture < 0) firstOtherNonCapture = i;
        }
        assertTrue(killerIdx >= 0);
        assertTrue(firstOtherNonCapture < 0 || killerIdx < firstOtherNonCapture,
                "Killer 应排在同层普通非吃子着法之前");
    }

    @Test
    void quiescenceDoesNotSearchIllegalCapture() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(9, 0, new Chariot(Color.BLACK, 9, 0));
        b.set(9, 2, new Horse(Color.RED, 9, 2));      // 被黑车牵制在底线
        b.set(7, 1, new Chariot(Color.BLACK, 7, 1));  // 马可吃但会暴露将帅

        assertFalse(MoveValidator.isCheck(b, Color.RED));
        List<Move> legal = MoveValidator.getAllLegalMoves(b, Color.RED);
        assertTrue(legal.stream().noneMatch(m ->
                m.piece.type == PieceType.HORSE && m.toRow == 7 && m.toCol == 1));

        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.beginSearch();
        int eval = new Evaluator().evaluate(b);
        int score = ai.quiescence(b, -1000000, 1000000, Color.RED, 2);
        assertEquals(eval, score, "静态搜索不应搜索送将吃子着法");
    }

    @Test
    void quiescenceInCheckSearchesEvasionsAndDoesNotStandPat() {
        Board b = new Board();
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(9, 3, new King(Color.RED, 9, 3));
        b.set(1, 4, new Chariot(Color.RED, 1, 4)); // 将军且无保护

        assertTrue(MoveValidator.isCheck(b, Color.BLACK));
        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.beginSearch();
        int score = ai.quiescence(b, -1000000, 1000000, Color.BLACK, 2);
        assertTrue(score > -500, "被将军时应搜索解将着法（吃车），实际 " + score);
    }

    @Test
    void quiescenceInCheckWithNoEvasionsReturnsMateScore() {
        Board b = new Board();
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(1, 4, new Chariot(Color.RED, 1, 4));
        b.set(2, 4, new Chariot(Color.RED, 2, 4));
        b.set(0, 0, new Chariot(Color.RED, 0, 0));

        assertTrue(MoveValidator.isCheck(b, Color.BLACK));
        assertEquals(0, MoveValidator.getAllLegalMoves(b, Color.BLACK).size());

        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.beginSearch();
        int score = ai.quiescence(b, -1000000, 1000000, Color.BLACK, 3);
        assertEquals(-(90000 + 3 * 50), score);
    }

    @Test
    void ttMateScoresNormalizedByPly() {
        int mateAtPly3 = -(90000 + 3 * 50);
        int stored = ChessAI.scoreToTT(mateAtPly3, 3);
        assertEquals(-90000, stored);
        assertEquals(mateAtPly3, ChessAI.scoreFromTT(stored, 3));
        assertEquals(-(90000 + 5 * 50), ChessAI.scoreFromTT(stored, 5));

        int winAtPly2 = 90000 + 3 * 50;
        int storedWin = ChessAI.scoreToTT(winAtPly2, 2);
        assertEquals(90000 + 50, storedWin);
        assertEquals(winAtPly2, ChessAI.scoreFromTT(storedWin, 2));
        assertEquals(90000 + 6 * 50, ChessAI.scoreFromTT(storedWin, 5));
    }

    @Test
    void ttMateScoreRestoredForDifferentPly() {
        // 红方一步杀：车 (2,0) -> (0,0)
        Board b = new Board();
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(9, 3, new King(Color.RED, 9, 3));
        b.set(1, 3, new Chariot(Color.RED, 1, 3));
        b.set(2, 0, new Chariot(Color.RED, 2, 0));

        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.beginSearch();
        int atPly1 = ai.alphaBeta(b, 2, -1000000, 1000000, Color.RED, 1);
        assertEquals(90000 + 2 * 50, atPly1);

        // 命中置换表时应按当前 ply 还原将杀分：ply3 正将杀分 = 90000 + (3+1)*50
        int atPly3 = ai.alphaBeta(b, 2, -1000000, 1000000, Color.RED, 3);
        assertEquals(90000 + 4 * 50, atPly3);
    }

    @Test
    void difficultyConfigIsSingleSource() {
        for (Difficulty d : Difficulty.values()) {
            ChessAI ai = new ChessAI(d);
            assertEquals(d.maxDepth, ai.getMaxDepth());
            assertEquals(d.softTimeLimitMs, ai.getSoftTimeLimitMs());
            assertEquals(d.hardTimeLimitMs, ai.getHardTimeLimitMs());
            assertTrue(ai.getSoftTimeLimitMs() <= ai.getHardTimeLimitMs());
            assertTrue(d.webSoftTimeLimitMs <= d.webHardTimeLimitMs);
            assertTrue(d.webSoftTimeLimitMs <= d.softTimeLimitMs);
        }
        assertEquals(4, Difficulty.EASY.maxDepth);
        assertEquals(6, Difficulty.MEDIUM.maxDepth);
        assertEquals(10, Difficulty.HARD.maxDepth);
        assertEquals(6000, Difficulty.HARD.softTimeLimitMs);
        assertEquals(8000, Difficulty.HARD.hardTimeLimitMs);
    }

    @Test
    void easyBlunderSometimesChoosesNonBestMove() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(5, 0, new Chariot(Color.RED, 5, 0));
        b.set(5, 4, new Chariot(Color.BLACK, 5, 4));

        List<Move> legal = MoveValidator.getAllLegalMoves(b, Color.RED);
        Move capture = null;
        for (Move m : legal) {
            if (m.toRow == 5 && m.toCol == 4) capture = m;
        }
        assertNotNull(capture);

        ChessAI ai = new ChessAI(Difficulty.EASY);
        ai.setRandomSeed(12345L);
        ai.setSoftTimeLimitMs(200);
        ai.setHardTimeLimitMs(400);

        int trials = 30;
        int nonBest = 0;
        for (int i = 0; i < trials; i++) {
            Move m = ai.getBestMove(b, Color.RED);
            assertNotNull(m);
            final Move chosen = m;
            assertTrue(legal.stream().anyMatch(x -> x.equals(chosen)), "返回非法着法");
            if (!m.equals(capture)) nonBest++;
        }
        assertTrue(nonBest > 0, "EASY 应出现拟人失误");
        assertTrue(nonBest < trials, "EASY 仍应多数选择最优着");
    }
}
