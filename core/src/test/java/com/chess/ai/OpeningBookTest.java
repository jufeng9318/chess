package com.chess.ai;

import com.chess.model.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpeningBookTest {

    @Test
    void bookEntriesAreAllLegal() {
        OpeningBook book = new OpeningBook(42L);
        assertEquals(0, book.getRejectedLineCount(), "开局库存在非法线路");
        assertTrue(book.getEntryCount() >= 200,
                "开局库着法数量不足: " + book.getEntryCount());

        for (OpeningBook.BookSample s : book.getSamples()) {
            String[] parts = s.fen.split("\\s+");
            Board board = FenCodec.parse(s.fen);
            Color side = FenCodec.parseSide(parts[1]);
            boolean found = false;
            for (Move m : MoveValidator.getAllLegalMoves(board, side)) {
                if (m.fromRow == s.fromRow && m.fromCol == s.fromCol
                        && m.toRow == s.toRow && m.toCol == s.toCol) {
                    found = true;
                    break;
                }
            }
            assertTrue(found, "非法库着法 " + s.fromRow + "," + s.fromCol
                    + " -> " + s.toRow + "," + s.toCol + " @ " + s.fen);
        }
    }

    @Test
    void initialPositionReturnsLegalBookMove() {
        Board board = new Board();
        board.init();
        OpeningBook book = new OpeningBook(7L);
        for (int i = 0; i < 20; i++) {
            Move m = book.findBookMove(board, Color.RED);
            assertNotNull(m);
            final Move chosen = m;
            assertTrue(MoveValidator.getAllLegalMoves(board, Color.RED)
                    .stream().anyMatch(x -> x.equals(chosen)));
        }
    }

    @Test
    void illegalBookMoveIsRejected() {
        Board board = new Board();
        board.init();
        OpeningBook book = new OpeningBook(1L);
        book.clearForTest();
        // 将帅不能从 (9,4) 跳到 (0,0)
        book.putForTest(board, Color.RED, 9, 4, 0, 0);
        assertNull(book.findBookMove(board, Color.RED));
    }

    @Test
    void legalInjectedMoveIsAccepted() {
        Board board = new Board();
        board.init();
        OpeningBook book = new OpeningBook(1L);
        book.clearForTest();
        book.putForTest(board, Color.RED, 7, 7, 7, 4);
        Move m = book.findBookMove(board, Color.RED);
        assertNotNull(m);
        assertEquals(7, m.fromRow);
        assertEquals(7, m.fromCol);
        assertEquals(7, m.toRow);
        assertEquals(4, m.toCol);
    }
}
