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
    void killerMoveOrderedBeforeQuietMoves() {
        Board b = new Board();
        b.init();
        List<Move> moves = MoveValidator.getAllLegalMoves(b, Color.RED);
        Move killer = null;
        for (Move m : moves) {
            if (m.captured == null && m.piece.type == PieceType.HORSE) {
                killer = m;
                break;
            }
        }
        assertNotNull(killer);

        ChessAI ai = new ChessAI(2);
        ai.beginSearch();
        ai.recordKiller(killer, 5);

        List<Move> fresh = MoveValidator.getAllLegalMoves(b, Color.RED);
        ai.sortMoves(fresh, Color.RED, 5);
        Move firstQuiet = null;
        for (Move m : fresh) {
            if (m.captured == null) {
                firstQuiet = m;
                break;
            }
        }
        assertNotNull(firstQuiet);
        assertEquals(killer, firstQuiet);
    }

    @Test
    void quiescenceDoesNotSearchIllegalCapture() {
        // 红马被黑车钉在底线，吃车会暴露红帅，属于非法着法
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(9, 0, new Chariot(Color.BLACK, 9, 0)); // 沿底线牵制
        b.set(9, 2, new Horse(Color.RED, 9, 2));     // 被牵制的马
        b.set(7, 1, new Chariot(Color.BLACK, 7, 1)); // 马可以吃但会导致己方被将军

        assertFalse(MoveValidator.isCheck(b, Color.RED));
        int eval = new Evaluator().evaluate(b);

        ChessAI ai = new ChessAI(2);
        ai.beginSearch();
        int q = ai.quiescence(b, -1000000, 1000000, Color.RED, 1);
        assertEquals(eval, q);
    }

    @Test
    void quiescenceHandlesCheckEvasion() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(8, 4, new Chariot(Color.BLACK, 8, 4)); // 将军
        assertTrue(MoveValidator.isCheck(b, Color.RED));

        int evalBefore = new Evaluator().evaluate(b);
        ChessAI ai = new ChessAI(2);
        ai.beginSearch();
        int q = ai.quiescence(b, -1000000, 1000000, Color.RED, 1);
        assertTrue(q > evalBefore + 500,
                "被将军时应搜索解将着法（吃车），q=" + q + " evalBefore=" + evalBefore);
    }

    @Test
    void quiescenceDetectsCheckmate() {
        Board b = new Board();
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(9, 3, new King(Color.RED, 9, 3));
        b.set(0, 0, new Chariot(Color.RED, 0, 0));
        b.set(1, 3, new Pawn(Color.RED, 1, 3));
        assertTrue(MoveValidator.isCheck(b, Color.BLACK));
        assertEquals(0, MoveValidator.getAllLegalMoves(b, Color.BLACK).size());

        ChessAI ai = new ChessAI(2);
        ai.beginSearch();
        int q = ai.quiescence(b, -1000000, 1000000, Color.BLACK, 2);
        assertEquals(-(90000 + 2 * 50), q);
    }

    @Test
    void transpositionTableAdjustsMateScoreByPly() {
        Board b = stalemateBoard();
        ChessAI ai = new ChessAI(Difficulty.EASY);
        long hash = ai.zobristHash(b, Color.BLACK);
        ai.ttRecord(hash, 2, -(90000 + 50), -1000000, 1000000, 1);

        int probed = ai.ttProbe(hash, 2, -1000000, 1000000, 4);
        assertEquals(-(90000 + 4 * 50), probed);

        // EXACT 类型：原始分数一致
        assertEquals(-(90000 + 200), ai.ttProbe(hash, 2, -1000000, 1000000, 4));
    }

    @Test
    void difficultyConfigIsSingleSource() {
        Difficulty[] all = Difficulty.values();
        for (Difficulty d : all) {
            ChessAI ai = new ChessAI(d);
            assertEquals(d.maxDepth, ai.getMaxDepth());
            assertEquals(d.softTimeLimitMs, ai.getSoftTimeLimitMs());
            assertEquals(d.hardTimeLimitMs, ai.getHardTimeLimitMs());
        }
        ChessAI webHard = new ChessAI(Difficulty.HARD, true);
        assertEquals(Difficulty.HARD.webSoftTimeLimitMs, webHard.getSoftTimeLimitMs());
        assertTrue(Difficulty.EASY.mistakeRate > 0);
        assertEquals(0.0, Difficulty.HARD.mistakeRate);
    }

    @Test
    void easyMistakeSelectionPicksSuboptimalWithFixedSeed() {
        Board b = new Board();
        b.init();
        List<Move> moves = MoveValidator.getAllLegalMoves(b, Color.RED);
        int[] scores = new int[moves.size()];
        for (int i = 0; i < moves.size(); i++) scores[i] = moves.size() - i;
        Move best = moves.get(0);

        ChessAI easy = new ChessAI(Difficulty.EASY, 42L);
        int different = 0;
        for (int i = 0; i < 200; i++) {
            Move pick = easy.pickSuboptimal(moves, scores, best);
            assertTrue(moves.contains(pick));
            if (!pick.equals(best)) different++;
        }
        assertTrue(different > 0, "EASY 应按概率选择次优候选");
    }
}
