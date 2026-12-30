package com.chess.game;

import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Piece;
import com.chess.model.PieceType;

import java.util.Random;

/**
 * 局面签名（棋子布局 + 轮走方），用于重复局面、长将与自然限着判定。
 * 采用固定种子的 Zobrist 哈希，保证同一局面在任意时刻得到相同签名。
 */
public final class PositionKey {
    private static final int TYPE_COUNT = PieceType.values().length;
    private static final long[][][][] PIECE_KEYS =
            new long[Board.ROWS][Board.COLS][TYPE_COUNT][2];
    private static final long SIDE_KEY;

    static {
        Random rng = new Random(20240521L);
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                for (int t = 0; t < TYPE_COUNT; t++) {
                    for (int ci = 0; ci < 2; ci++) {
                        PIECE_KEYS[r][c][t][ci] = rng.nextLong();
                    }
                }
            }
        }
        SIDE_KEY = rng.nextLong();
    }

    private PositionKey() {
    }

    /** 计算局面签名，sideToMove 为当前轮走方 */
    public static long compute(Board board, Color sideToMove) {
        long h = 0;
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                Piece p = board.get(r, c);
                if (p != null) {
                    int ci = p.color == Color.RED ? 0 : 1;
                    h ^= PIECE_KEYS[r][c][p.type.ordinal()][ci];
                }
            }
        }
        if (sideToMove == Color.BLACK) h ^= SIDE_KEY;
        return h;
    }
}
