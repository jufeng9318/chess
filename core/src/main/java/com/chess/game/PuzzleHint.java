package com.chess.game;

/**
 * 残局提示结果：着法坐标与来源（内置解法 / 引擎推荐）。
 */
public class PuzzleHint {
    public final int fromRow;
    public final int fromCol;
    public final int toRow;
    public final int toCol;
    public final boolean fromSolution;

    public PuzzleHint(int fromRow, int fromCol, int toRow, int toCol, boolean fromSolution) {
        this.fromRow = fromRow;
        this.fromCol = fromCol;
        this.toRow = toRow;
        this.toCol = toCol;
        this.fromSolution = fromSolution;
    }
}
