package com.chess.game;

import com.chess.model.*;
import com.chess.pieces.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ChineseNotationTest {

    private static Move findMove(Board board, int fr, int fc, int tr, int tc) {
        Piece piece = board.get(fr, fc);
        assertNotNull(piece, "起始格应有棋子");
        for (Move m : MoveValidator.getLegalMoves(board, piece)) {
            if (m.toRow == tr && m.toCol == tc) return m;
        }
        throw new AssertionError("未找到合法着法: (" + fr + "," + fc + ")->(" + tr + "," + tc + ")");
    }

    private static Board initBoard() {
        Board b = new Board();
        b.init();
        return b;
    }

    @Test
    void standardOpeningNotations() {
        Board b = initBoard();
        assertEquals("炮二平五", ChineseNotation.describe(b, findMove(b, 7, 1, 7, 4)));
        assertEquals("马8进7", ChineseNotation.describe(b, findMove(b, 0, 7, 2, 6)));
        assertEquals("车一进一", ChineseNotation.describe(b, findMove(b, 9, 0, 8, 0)));
        assertEquals("士六进五", ChineseNotation.describe(b, findMove(b, 9, 5, 8, 4)));
        assertEquals("炮8平5", ChineseNotation.describe(b, findMove(b, 2, 7, 2, 4)));
        assertEquals("卒5进1", ChineseNotation.describe(b, findMove(b, 3, 4, 4, 4)));
        assertEquals("马2进3", ChineseNotation.describe(b, findMove(b, 0, 1, 2, 2)));
    }

    @Test
    void doublePawnFrontBack() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(5, 4, new Pawn(Color.RED, 5, 4));
        b.set(6, 4, new Pawn(Color.RED, 6, 4));

        assertEquals("前兵进一", ChineseNotation.describe(b, findMove(b, 5, 4, 4, 4)));

        Board b2 = new Board();
        b2.set(9, 4, new King(Color.RED, 9, 4));
        b2.set(0, 4, new King(Color.BLACK, 0, 4));
        b2.set(4, 4, new Pawn(Color.RED, 4, 4));
        b2.set(6, 4, new Pawn(Color.RED, 6, 4));
        assertEquals("后兵进一", ChineseNotation.describe(b2, findMove(b2, 6, 4, 5, 4)));
    }

    @Test
    void triplePawnUsesFrontMiddleBack() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(3, 4, new Pawn(Color.RED, 3, 4));
        b.set(4, 4, new Pawn(Color.RED, 4, 4));
        b.set(5, 4, new Pawn(Color.RED, 5, 4));

        assertEquals("前兵进一", ChineseNotation.describe(b, findMove(b, 3, 4, 2, 4)));
        assertEquals("中兵平四", ChineseNotation.describe(b, findMove(b, 4, 4, 4, 3)));
    }

    @Test
    void retreatAndHorizontalMoves() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(8, 0, new Chariot(Color.RED, 8, 0));
        b.set(2, 2, new Chariot(Color.BLACK, 2, 2));

        assertEquals("车一退一", ChineseNotation.describe(b, findMove(b, 8, 0, 9, 0)));
        assertEquals("车3平4", ChineseNotation.describe(b, findMove(b, 2, 2, 2, 3)));
    }
}
