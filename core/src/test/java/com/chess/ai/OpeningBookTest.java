package com.chess.ai;

import com.chess.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OpeningBookTest {

    @Test
    void bookIsExpandedAndAllEntriesAreLegal() {
        OpeningBook book = new OpeningBook();
        assertTrue(OpeningBook.size() >= 150,
                "开局库应扩充到足够条目，实际 " + OpeningBook.size());

        List<OpeningBook.Entry> entries = OpeningBook.allEntries();
        assertFalse(entries.isEmpty());
        for (OpeningBook.Entry e : entries) {
            List<Move> legal = MoveValidator.getAllLegalMoves(e.board, e.side);
            Move matched = null;
            for (Move m : legal) {
                if (m.fromRow == e.move.fromRow && m.fromCol == e.move.fromCol
                        && m.toRow == e.move.toRow && m.toCol == e.move.toCol) {
                    matched = m;
                    break;
                }
            }
            assertNotNull(matched, "库内着法不合法: " + e.move.fromRow + "," + e.move.fromCol
                    + " -> " + e.move.toRow + "," + e.move.toCol);
        }
    }

    @Test
    void initialPositionReturnsLegalBookMove() {
        OpeningBook book = new OpeningBook();
        Board board = new Board();
        board.init();
        List<Move> legal = MoveValidator.getAllLegalMoves(board, Color.RED);

        for (int i = 0; i < 30; i++) {
            Move move = book.findBookMove(board, Color.RED);
            assertNotNull(move);
            assertTrue(legal.contains(move), "开局库返回了非法着法: " + move);
        }
    }

    @Test
    void unknownPositionReturnsNull() {
        OpeningBook book = new OpeningBook();
        Board board = new Board();
        board.set(9, 4, new com.chess.pieces.King(Color.RED, 9, 4));
        board.set(0, 3, new com.chess.pieces.King(Color.BLACK, 0, 3));
        assertNull(book.findBookMove(board, Color.RED));
        assertNull(book.findBookMove(board, Color.BLACK));
    }
}
