package com.chess.model;

import com.chess.pieces.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FenCodecTest {

    @Test
    void standardOpeningRoundTrip() {
        Board board = new Board();
        board.init();
        String fen = FenCodec.format(board, Color.RED);
        assertEquals("rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR r - 0 1", fen);

        Board parsed = FenCodec.parse(fen);
        assertEquals(fen, FenCodec.format(parsed, Color.RED));
        assertEquals(PieceType.KING, parsed.get(9, 4).type);
        assertEquals(Color.RED, parsed.get(9, 4).color);
        assertEquals(PieceType.KING, parsed.get(0, 4).type);
        assertEquals(Color.BLACK, parsed.get(0, 4).color);
        assertEquals(PieceType.CANNON, parsed.get(7, 1).type);
        assertEquals(Color.RED, parsed.get(7, 1).color);
        assertNull(parsed.get(5, 4));
    }

    @Test
    void customPositionRoundTripAndSide() {
        Board board = new Board();
        board.set(9, 3, new King(Color.RED, 9, 3));
        board.set(0, 4, new King(Color.BLACK, 0, 4));
        board.set(1, 3, new Chariot(Color.RED, 1, 3));
        board.set(4, 4, new Cannon(Color.BLACK, 4, 4));
        board.set(6, 2, new Pawn(Color.RED, 6, 2));

        String fen = FenCodec.format(board, Color.BLACK);
        Board parsed = FenCodec.parse(fen);
        assertEquals(fen, FenCodec.format(parsed, Color.BLACK));
        assertEquals(Color.BLACK, FenCodec.parseSide(fen.split("\\s+")[1]));
        assertEquals(PieceType.CHARIOT, parsed.get(1, 3).type);
        assertEquals(Color.RED, parsed.get(1, 3).color);
        assertEquals(PieceType.CANNON, parsed.get(4, 4).type);
        assertEquals(Color.BLACK, parsed.get(4, 4).color);
        assertEquals(PieceType.PAWN, parsed.get(6, 2).type);
    }

    @Test
    void parseAcceptsStandardWMarker() {
        String fen = "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w - - 0 1";
        assertEquals(Color.RED, FenCodec.parseSide(fen.split("\\s+")[1]));
        Board parsed = FenCodec.parse(fen);
        assertEquals(32, countPieces(parsed));
    }

    @Test
    void invalidFenThrows() {
        assertThrows(IllegalArgumentException.class, () -> FenCodec.parse(""));
        assertThrows(IllegalArgumentException.class, () -> FenCodec.parse("rnbakabnr/9/9/9/9/9/9/9/9"));
        assertThrows(IllegalArgumentException.class, () -> FenCodec.parse("rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNQ"));
        assertThrows(IllegalArgumentException.class, () -> FenCodec.parse("rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR x - 0 1"));
        assertThrows(IllegalArgumentException.class, () -> FenCodec.parse("rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNRR r"));
    }

    private int countPieces(Board board) {
        int n = 0;
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                if (board.get(r, c) != null) n++;
            }
        }
        return n;
    }
}
