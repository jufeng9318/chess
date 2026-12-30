package com.chess.ai;

import com.chess.model.*;
import com.chess.pieces.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
