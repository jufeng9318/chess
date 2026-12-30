package com.chess.model;

import com.chess.pieces.*;

/**
 * 中国象棋 FEN 编解码。
 * 格式与 ElephantEyeEngine.toFen 一致：行序 row 0 → 9，每行从右到左（col 8 → 0），
 * 大写为红方、小写为黑方，空格后用 r/b 表示轮走方。
 */
public final class FenCodec {

    private FenCodec() {
    }

    public static String format(Board board, Color sideToMove) {
        StringBuilder fen = new StringBuilder();
        for (int r = 0; r < Board.ROWS; r++) {
            int empty = 0;
            for (int c = Board.COLS - 1; c >= 0; c--) {
                Piece p = board.get(r, c);
                if (p == null) {
                    empty++;
                } else {
                    if (empty > 0) {
                        fen.append(empty);
                        empty = 0;
                    }
                    fen.append(toFenChar(p));
                }
            }
            if (empty > 0) fen.append(empty);
            if (r < Board.ROWS - 1) fen.append('/');
        }
        fen.append(' ').append(sideToMove == Color.RED ? 'r' : 'b');
        fen.append(" - 0 1");
        return fen.toString();
    }

    public static Board parse(String fen) {
        if (fen == null || fen.trim().isEmpty()) {
            throw new IllegalArgumentException("FEN 不能为空");
        }
        String[] fields = fen.trim().split("\\s+");
        String[] rows = fields[0].split("/");
        if (rows.length != Board.ROWS) {
            throw new IllegalArgumentException("FEN 行数应为 " + Board.ROWS + "，实际为 " + rows.length);
        }

        Board board = new Board();
        for (int r = 0; r < Board.ROWS; r++) {
            int col = Board.COLS - 1;
            for (int i = 0; i < rows[r].length(); i++) {
                char ch = rows[r].charAt(i);
                if (ch >= '1' && ch <= '9') {
                    col -= (ch - '0');
                } else {
                    if (col < 0) {
                        throw new IllegalArgumentException("第 " + r + " 行棋子超出棋盘宽度");
                    }
                    Piece piece = fromFenChar(ch, r, col);
                    if (piece == null) {
                        throw new IllegalArgumentException("非法 FEN 字符: " + ch);
                    }
                    board.set(r, col, piece);
                    col--;
                }
            }
            if (col != -1) {
                throw new IllegalArgumentException("第 " + r + " 行列数应为 " + Board.COLS + "，实际为 " + (Board.COLS - 1 - col));
            }
        }

        Color side = parseSide(fields.length > 1 ? fields[1] : "r");
        // 轮走方字段暂不存入 Board，调用方通过 parseSide 获取
        return board;
    }

    /** 解析 FEN 的轮走方字段（支持 r/w 表示红方，b 表示黑方） */
    public static Color parseSide(String sideField) {
        if (sideField == null || sideField.isEmpty()) {
            throw new IllegalArgumentException("缺少轮走方字段");
        }
        char ch = sideField.charAt(0);
        if (ch == 'r' || ch == 'R' || ch == 'w' || ch == 'W') return Color.RED;
        if (ch == 'b' || ch == 'B') return Color.BLACK;
        throw new IllegalArgumentException("非法轮走方字段: " + sideField);
    }

    private static char toFenChar(Piece p) {
        char ch = switch (p.type) {
            case KING -> 'k';
            case CHARIOT -> 'r';
            case HORSE -> 'n';
            case ELEPHANT -> 'b';
            case ADVISOR -> 'a';
            case CANNON -> 'c';
            case PAWN -> 'p';
        };
        return p.color == Color.RED ? Character.toUpperCase(ch) : ch;
    }

    private static Piece fromFenChar(char ch, int row, int col) {
        Color color = Character.isUpperCase(ch) ? Color.RED : Color.BLACK;
        char lower = Character.toLowerCase(ch);
        return switch (lower) {
            case 'k' -> new King(color, row, col);
            case 'r' -> new Chariot(color, row, col);
            case 'n', 'h' -> new Horse(color, row, col);
            case 'b', 'e' -> new Elephant(color, row, col);
            case 'a', 'd' -> new Advisor(color, row, col);
            case 'c' -> new Cannon(color, row, col);
            case 'p' -> new Pawn(color, row, col);
            default -> null;
        };
    }
}
