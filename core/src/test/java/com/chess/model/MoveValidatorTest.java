package com.chess.model;

import com.chess.pieces.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MoveValidatorTest {

    private static boolean hasTo(List<Move> moves, int row, int col) {
        for (Move m : moves) {
            if (m.toRow == row && m.toCol == col) return true;
        }
        return false;
    }

    private static boolean hasMove(List<Move> moves, int fr, int fc, int tr, int tc) {
        for (Move m : moves) {
            if (m.fromRow == fr && m.fromCol == fc && m.toRow == tr && m.toCol == tc) return true;
        }
        return false;
    }

    @Test
    void horseBlockedLeg() {
        Board b = new Board();
        Horse horse = new Horse(Color.RED, 5, 4);
        b.set(5, 4, horse);
        b.set(4, 4, new Pawn(Color.RED, 4, 4)); // 蹩上方马腿

        List<Move> moves = MoveValidator.getHorseMoves(b, horse);
        assertFalse(hasTo(moves, 3, 3));
        assertFalse(hasTo(moves, 3, 5));
        assertTrue(hasTo(moves, 4, 2));
        assertTrue(hasTo(moves, 4, 6));
        assertTrue(hasTo(moves, 6, 2));
        assertTrue(hasTo(moves, 6, 6));
        assertTrue(hasTo(moves, 7, 3));
        assertTrue(hasTo(moves, 7, 5));
        assertEquals(6, moves.size());
    }

    @Test
    void elephantBlockedEyeAndCannotCrossRiver() {
        Board b = new Board();
        Elephant e = new Elephant(Color.RED, 9, 2);
        b.set(9, 2, e);
        b.set(8, 3, new Pawn(Color.RED, 8, 3)); // 塞 (7,4) 象眼

        List<Move> moves = MoveValidator.getElephantMoves(b, e);
        assertFalse(hasTo(moves, 7, 4));
        assertTrue(hasTo(moves, 7, 0));
        assertEquals(1, moves.size());

        Board b2 = new Board();
        Elephant e2 = new Elephant(Color.RED, 5, 2);
        b2.set(5, 2, e2);
        List<Move> moves2 = MoveValidator.getElephantMoves(b2, e2);
        assertFalse(hasTo(moves2, 3, 0)); // 红象不能过河
        assertFalse(hasTo(moves2, 3, 4));
        assertTrue(hasTo(moves2, 7, 0));
        assertTrue(hasTo(moves2, 7, 4));
    }

    @Test
    void cannonMovesAndCapturesOverScreen() {
        Board b = new Board();
        Cannon cannon = new Cannon(Color.RED, 7, 1);
        b.set(7, 1, cannon);
        b.set(5, 1, new Pawn(Color.RED, 5, 1));        // 炮架
        b.set(3, 1, new Chariot(Color.BLACK, 3, 1));   // 翻山目标

        List<Move> moves = MoveValidator.getCannonMoves(b, cannon);
        assertTrue(hasTo(moves, 6, 1));  // 空格可走
        assertFalse(hasTo(moves, 5, 1)); // 不能吃己方炮架
        assertTrue(hasTo(moves, 3, 1));  // 隔一子吃敌子
        assertTrue(hasTo(moves, 9, 1));  // 后方空格可走

        // 无炮架不能吃子
        Cannon cannon2 = new Cannon(Color.RED, 7, 7);
        b.set(7, 7, cannon2);
        b.set(4, 7, new Chariot(Color.BLACK, 4, 7));
        List<Move> moves2 = MoveValidator.getCannonMoves(b, cannon2);
        assertFalse(hasTo(moves2, 4, 7));
        assertTrue(hasTo(moves2, 6, 7));
        assertTrue(hasTo(moves2, 5, 7));
    }

    @Test
    void pawnMovesBeforeAndAfterRiver() {
        Board b = new Board();
        Pawn p = new Pawn(Color.RED, 6, 4);
        b.set(6, 4, p);
        List<Move> moves = MoveValidator.getPawnMoves(b, p);
        assertEquals(1, moves.size());
        assertTrue(hasTo(moves, 5, 4));

        b.set(6, 4, null);
        Pawn p2 = new Pawn(Color.RED, 4, 4);
        b.set(4, 4, p2);
        List<Move> moves2 = MoveValidator.getPawnMoves(b, p2);
        assertEquals(3, moves2.size());
        assertTrue(hasTo(moves2, 3, 4));
        assertTrue(hasTo(moves2, 4, 3));
        assertTrue(hasTo(moves2, 4, 5));

        b.set(4, 4, null);
        Pawn bp = new Pawn(Color.BLACK, 5, 4);
        b.set(5, 4, bp);
        List<Move> moves3 = MoveValidator.getPawnMoves(b, bp);
        assertEquals(3, moves3.size());
        assertTrue(hasTo(moves3, 6, 4));
        assertTrue(hasTo(moves3, 5, 3));
        assertTrue(hasTo(moves3, 5, 5));
    }

    @Test
    void kingStaysInPalace() {
        Board b = new Board();
        King k = new King(Color.RED, 9, 4);
        b.set(9, 4, k);
        List<Move> moves = MoveValidator.getKingMoves(b, k);
        assertEquals(3, moves.size());
        assertTrue(hasTo(moves, 8, 4));
        assertTrue(hasTo(moves, 9, 3));
        assertTrue(hasTo(moves, 9, 5));
    }

    @Test
    void kingsFacingCountsAsCheck() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 4, new King(Color.BLACK, 0, 4));

        assertTrue(MoveValidator.isKingsFacing(b));
        assertTrue(MoveValidator.isCheck(b, Color.RED));
        assertTrue(MoveValidator.isCheck(b, Color.BLACK));

        b.set(5, 4, new Pawn(Color.RED, 5, 4));
        assertFalse(MoveValidator.isKingsFacing(b));
        assertFalse(MoveValidator.isCheck(b, Color.RED));
        assertFalse(MoveValidator.isCheck(b, Color.BLACK));
    }

    @Test
    void movingBlockerThatExposesKingsFacingIsIllegal() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 4, new King(Color.BLACK, 0, 4));
        b.set(5, 4, new Chariot(Color.RED, 5, 4)); // 唯一遮挡

        List<Move> legal = MoveValidator.getAllLegalMoves(b, Color.RED);
        assertFalse(hasMove(legal, 5, 4, 5, 3)); // 移出中线暴露将帅对面
        assertTrue(hasMove(legal, 5, 4, 4, 4));  // 沿线移动仍遮挡，合法
        assertTrue(hasMove(legal, 5, 4, 6, 4));
    }

    @Test
    void pinnedPieceCannotExposeKing() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 4, new Chariot(Color.BLACK, 0, 4)); // 黑车牵制
        Horse pinned = new Horse(Color.RED, 5, 4);
        b.set(5, 4, pinned);

        List<Move> legal = MoveValidator.getAllLegalMoves(b, Color.RED);
        assertTrue(legal.stream().noneMatch(m -> m.piece == pinned));
        assertTrue(legal.stream().anyMatch(m -> m.toRow == 8 && m.toCol == 4));
    }

    @Test
    void chariotCheckDetected() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 4, new Chariot(Color.BLACK, 0, 4));
        assertTrue(MoveValidator.isCheck(b, Color.RED));
    }

    @Test
    void directCheckDetectionByCannon() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(5, 4, new Cannon(Color.BLACK, 5, 4));
        assertFalse(MoveValidator.isCheck(b, Color.RED), "无炮架不应将军");

        b.set(7, 4, new Pawn(Color.RED, 7, 4)); // 炮架
        assertTrue(MoveValidator.isCheck(b, Color.RED), "一个炮架应将军");

        b.set(8, 4, new Pawn(Color.RED, 8, 4)); // 两个炮架挡住
        assertFalse(MoveValidator.isCheck(b, Color.RED), "两个棋子应挡住炮");
    }

    @Test
    void directCheckDetectionByHorse() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(7, 3, new Horse(Color.BLACK, 7, 3));
        assertTrue(MoveValidator.isCheck(b, Color.RED));

        b.set(8, 3, new Pawn(Color.RED, 8, 3)); // 蹩马腿
        assertFalse(MoveValidator.isCheck(b, Color.RED));
    }

    @Test
    void directCheckDetectionByPawn() {
        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));

        b.set(8, 4, new Pawn(Color.BLACK, 8, 4));
        assertTrue(MoveValidator.isCheck(b, Color.RED), "黑卒正面将军");

        b.set(8, 4, null);
        b.set(9, 3, new Pawn(Color.BLACK, 9, 3));
        assertTrue(MoveValidator.isCheck(b, Color.RED), "过河黑卒横向将军");

        // 红兵对黑将
        Board b2 = new Board();
        b2.set(0, 4, new King(Color.BLACK, 0, 4));
        b2.set(9, 3, new King(Color.RED, 9, 3));
        b2.set(1, 4, new Pawn(Color.RED, 1, 4));
        assertTrue(MoveValidator.isCheck(b2, Color.BLACK));

        b2.set(1, 4, null);
        b2.set(0, 5, new Pawn(Color.RED, 0, 5));
        assertTrue(MoveValidator.isCheck(b2, Color.BLACK), "过河红兵横向将军");
    }

    @Test
    void directIsCheckMatchesBruteForceOnRandomPositions() {
        Board board = new Board();
        board.init();
        java.util.Random rng = new java.util.Random(20270101L);
        for (int ply = 0; ply < 50; ply++) {
            assertEquals(bruteIsCheck(board, Color.RED), MoveValidator.isCheck(board, Color.RED),
                    "ply " + ply + " RED");
            assertEquals(bruteIsCheck(board, Color.BLACK), MoveValidator.isCheck(board, Color.BLACK),
                    "ply " + ply + " BLACK");
            List<Move> moves = MoveValidator.getAllLegalMoves(board, Color.RED);
            if (moves.isEmpty()) break;
            Move pick = moves.get(rng.nextInt(moves.size()));
            pick.execute(board);
            List<Move> reply = MoveValidator.getAllLegalMoves(board, Color.BLACK);
            if (reply.isEmpty()) break;
            Move pick2 = reply.get(rng.nextInt(reply.size()));
            pick2.execute(board);
        }
    }

    private static boolean bruteIsCheck(Board board, Color color) {
        Piece king = null;
        for (int r = 0; r < Board.ROWS && king == null; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                Piece p = board.get(r, c);
                if (p != null && p.type == PieceType.KING && p.color == color) {
                    king = p;
                    break;
                }
            }
        }
        if (king == null) return true;
        if (MoveValidator.isKingsFacing(board)) return true;
        Color enemy = color.opposite();
        for (Piece p : board.getAllPieces(enemy)) {
            for (Move m : MoveValidator.getLegalMoves(board, p)) {
                if (m.toRow == king.row && m.toCol == king.col) return true;
            }
        }
        return false;
    }
}
