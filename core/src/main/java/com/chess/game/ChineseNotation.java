package com.chess.game;

import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.Piece;
import com.chess.model.PieceType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 中国象棋中文记谱生成器。
 * 约定：列号从棋盘 col 0 → col 8 依次为 1 → 9；红方用中文数字，黑方用阿拉伯数字。
 * 车/炮/兵/将直行用进/退+步数，横移用平+目标列；马/相/仕用进/退+目标列。
 * 同列同兵种多子时使用 前/后/中（四子以上中间用二、三…）前缀。
 */
public final class ChineseNotation {
    private static final String[] RED_NUM = {"", "一", "二", "三", "四", "五", "六", "七", "八", "九"};

    private ChineseNotation() {
    }

    /** 根据走子前的棋盘与着法生成中文记谱（不修改棋盘） */
    public static String describe(Board before, Move move) {
        Piece p = before.get(move.fromRow, move.fromCol);
        if (p == null) p = move.piece;
        if (p == null) throw new IllegalArgumentException("起始格没有棋子");

        Color color = p.color;
        String pieceName = pieceName(p.type, color);

        // 同列同兵种（同色）棋子列表
        List<Piece> sameColumn = new ArrayList<>();
        for (int r = 0; r < Board.ROWS; r++) {
            Piece q = before.get(r, move.fromCol);
            if (q != null && q.color == color && q.type == p.type) {
                sameColumn.add(q);
            }
        }

        String prefix;
        if (sameColumn.size() >= 2) {
            // 越靠前（接近对方底线）排越前
            sameColumn.sort(color == Color.RED
                    ? Comparator.comparingInt(a -> a.row)
                    : (a, b) -> Integer.compare(b.row, a.row));
            int idx = 0;
            for (int i = 0; i < sameColumn.size(); i++) {
                if (sameColumn.get(i).row == move.fromRow) {
                    idx = i;
                    break;
                }
            }
            prefix = positionPrefix(idx, sameColumn.size()) + pieceName;
        } else {
            prefix = pieceName + fileLabel(move.fromCol, color);
        }

        boolean forward = color == Color.RED
                ? move.toRow < move.fromRow
                : move.toRow > move.fromRow;

        String action;
        if (move.toRow == move.fromRow) {
            action = "平" + fileLabel(move.toCol, color);
        } else if (p.type == PieceType.HORSE
                || p.type == PieceType.ELEPHANT
                || p.type == PieceType.ADVISOR) {
            action = (forward ? "进" : "退") + fileLabel(move.toCol, color);
        } else {
            action = (forward ? "进" : "退") + numLabel(Math.abs(move.toRow - move.fromRow), color);
        }
        return prefix + action;
    }

    private static String positionPrefix(int idx, int count) {
        if (idx == 0) return "前";
        if (idx == count - 1) return "后";
        if (count == 3) return "中";
        return numLabel(idx + 1, Color.RED);
    }

    private static String fileLabel(int col, Color color) {
        return numLabel(col + 1, color);
    }

    private static String numLabel(int n, Color color) {
        if (color == Color.RED) {
            if (n >= 1 && n < RED_NUM.length) return RED_NUM[n];
            return String.valueOf(n);
        }
        return String.valueOf(n);
    }

    private static String pieceName(PieceType type, Color color) {
        boolean red = color == Color.RED;
        return switch (type) {
            case KING -> red ? "帅" : "将";
            case ADVISOR -> "士";
            case ELEPHANT -> red ? "相" : "象";
            case HORSE -> "马";
            case CHARIOT -> "车";
            case CANNON -> "炮";
            case PAWN -> red ? "兵" : "卒";
        };
    }
}
