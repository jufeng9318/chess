package com.chess.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PerftTest {

    private long perft(Board board, Color color, int depth) {
        if (depth == 0) return 1;
        List<Move> moves = MoveValidator.getAllLegalMoves(board, color);
        if (depth == 1) return moves.size();
        long nodes = 0;
        for (Move m : moves) {
            m.execute(board);
            nodes += perft(board, color.opposite(), depth - 1);
            m.undo(board);
        }
        return nodes;
    }

    @Test
    void initialPositionDepth1And2() {
        Board board = new Board();
        board.init();
        assertEquals(44, perft(board, Color.RED, 1));
        assertEquals(1920, perft(board, Color.RED, 2));
    }

    @Test
    void initialPositionDepth3() {
        Board board = new Board();
        board.init();
        assertEquals(79666, perft(board, Color.RED, 3));
    }
}
