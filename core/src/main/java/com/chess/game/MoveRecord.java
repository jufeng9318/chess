package com.chess.game;

/**
 * 棋谱中的单步记录：坐标、中文记谱与被吃棋子（无则为 null）。
 */
public class MoveRecord {
    public int fromRow;
    public int fromCol;
    public int toRow;
    public int toCol;
    public String notation;
    public String captured;

    public MoveRecord() {
    }

    public MoveRecord(int fromRow, int fromCol, int toRow, int toCol, String notation, String captured) {
        this.fromRow = fromRow;
        this.fromCol = fromCol;
        this.toRow = toRow;
        this.toCol = toCol;
        this.notation = notation;
        this.captured = captured;
    }
}
