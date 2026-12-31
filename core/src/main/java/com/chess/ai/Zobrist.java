package com.chess.ai;

import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Piece;

import java.util.Random;

/**
 * 局面 Zobrist 哈希（棋子位置 + 轮走方），供置换表与开局库共用。
 * 仅使用 core 允许的纯 Java 能力，兼容 TeaVM。
 */
public final class Zobrist {
    private static final long[][][][] PIECE_KEYS = new long[10][9][7][2];
    private static final long SIDE_KEY;

    static {
        Random rng = new Random(42);
        for (int r = 0; r < 10; r++) {
            for (int c = 0; c < 9; c++) {
                for (int t = 0; t < 7; t++) {
                    for (int ci = 0; ci < 2; ci++) {
                        PIECE_KEYS[r][c][t][ci] = rng.nextLong();
                    }
                }
            }
        }
        SIDE_KEY = rng.nextLong();
    }

    private Zobrist() {
    }

    public static long hash(Board board, Color side) {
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
        if (side == Color.BLACK) h ^= SIDE_KEY;
        return h;
    }
}
