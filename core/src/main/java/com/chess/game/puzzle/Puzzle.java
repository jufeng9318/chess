package com.chess.game.puzzle;

import com.chess.ai.Difficulty;
import com.chess.model.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 残局关卡数据模型。
 */
public class Puzzle {
    public final String id;
    public final String title;
    public final String source;
    public final String fen;
    public final Color playerColor;
    public final int moveLimit;
    public final List<PuzzleMove> solution;
    public final String hint;
    public final Difficulty difficulty;

    public Puzzle(String id, String title, String source, String fen,
                  Color playerColor, int moveLimit, List<PuzzleMove> solution,
                  String hint, Difficulty difficulty) {
        this.id = id;
        this.title = title == null ? "" : title;
        this.source = source == null ? "" : source;
        this.fen = fen;
        this.playerColor = playerColor;
        this.moveLimit = moveLimit;
        this.solution = Collections.unmodifiableList(new ArrayList<>(solution));
        this.hint = hint == null ? "" : hint;
        this.difficulty = difficulty == null ? Difficulty.MEDIUM : difficulty;
    }

    /** 一步坐标着法 */
    public static class PuzzleMove {
        public final int fromRow, fromCol, toRow, toCol;

        public PuzzleMove(int fromRow, int fromCol, int toRow, int toCol) {
            this.fromRow = fromRow;
            this.fromCol = fromCol;
            this.toRow = toRow;
            this.toCol = toCol;
        }

        public boolean matchesCoords(int fr, int fc, int tr, int tc) {
            return fromRow == fr && fromCol == fc && toRow == tr && toCol == tc;
        }

        @Override
        public String toString() {
            return fromRow + "," + fromCol + "," + toRow + "," + toCol;
        }
    }
}
