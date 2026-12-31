package com.chess.model;

import java.util.ArrayList;
import java.util.List;

public class MoveValidator {

    // === 辅助方法 ===

    public static boolean inPalace(Color color, int row, int col) {
        if (color == Color.RED) {
            return row >= 7 && row <= 9 && col >= 3 && col <= 5;
        } else {
            return row >= 0 && row <= 2 && col >= 3 && col <= 5;
        }
    }

    public static boolean inRiver(Color color, int row) {
        // 红方过河 = 进入黑方区域 row 0-4；黑方过河 = 进入红方区域 row 5-9
        if (color == Color.RED) return row <= 4;
        return row >= 5;
    }

    public static boolean isEmpty(Board board, int row, int col) {
        return board.get(row, col) == null;
    }

    public static boolean isEnemy(Board board, int row, int col, Color color) {
        Piece p = board.get(row, col);
        return p != null && p.color != color;
    }

    // === 各棋子移动规则 ===

    public static List<Move> getKingMoves(Board board, Piece king) {
        List<Move> moves = new ArrayList<>();
        int[][] dirs = {{0,1},{0,-1},{1,0},{-1,0}};
        for (int[] d : dirs) {
            int nr = king.row + d[0];
            int nc = king.col + d[1];
            if (inPalace(king.color, nr, nc)) {
                if (isEmpty(board, nr, nc) || isEnemy(board, nr, nc, king.color)) {
                    moves.add(new Move(king, nr, nc));
                }
            }
        }
        return moves;
    }

    public static List<Move> getAdvisorMoves(Board board, Piece advisor) {
        List<Move> moves = new ArrayList<>();
        int[][] dirs = {{1,1},{1,-1},{-1,1},{-1,-1}};
        for (int[] d : dirs) {
            int nr = advisor.row + d[0];
            int nc = advisor.col + d[1];
            if (inPalace(advisor.color, nr, nc)) {
                if (isEmpty(board, nr, nc) || isEnemy(board, nr, nc, advisor.color)) {
                    moves.add(new Move(advisor, nr, nc));
                }
            }
        }
        return moves;
    }

    public static List<Move> getElephantMoves(Board board, Piece elephant) {
        List<Move> moves = new ArrayList<>();
        int[][] dirs = {{2,2},{2,-2},{-2,2},{-2,-2}};
        for (int[] d : dirs) {
            int nr = elephant.row + d[0];
            int nc = elephant.col + d[1];
            if (nr < 0 || nr >= Board.ROWS || nc < 0 || nc >= Board.COLS) continue;
            if (inRiver(elephant.color, nr)) continue; // 象不能过河
            int eyeRow = (elephant.row + nr) / 2;
            int eyeCol = (elephant.col + nc) / 2;
            if (isEmpty(board, eyeRow, eyeCol)) {
                if (isEmpty(board, nr, nc) || isEnemy(board, nr, nc, elephant.color)) {
                    moves.add(new Move(elephant, nr, nc));
                }
            }
        }
        return moves;
    }

    public static List<Move> getHorseMoves(Board board, Piece horse) {
        List<Move> moves = new ArrayList<>();
        int[][] dirs = {{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}};
        for (int[] d : dirs) {
            int nr = horse.row + d[0];
            int nc = horse.col + d[1];
            if (nr < 0 || nr >= Board.ROWS || nc < 0 || nc >= Board.COLS) continue;
            int blockRow = horse.row + d[0] / 2;
            int blockCol = horse.col + d[1] / 2;
            if (!isEmpty(board, blockRow, blockCol)) continue; // 蹩马腿
            if (isEmpty(board, nr, nc) || isEnemy(board, nr, nc, horse.color)) {
                moves.add(new Move(horse, nr, nc));
            }
        }
        return moves;
    }

    public static List<Move> getChariotMoves(Board board, Piece chariot) {
        List<Move> moves = new ArrayList<>();
        int[][] dirs = {{0,1},{0,-1},{1,0},{-1,0}};
        for (int[] d : dirs) {
            int nr = chariot.row + d[0];
            int nc = chariot.col + d[1];
            while (nr >= 0 && nr < Board.ROWS && nc >= 0 && nc < Board.COLS) {
                if (isEmpty(board, nr, nc)) {
                    moves.add(new Move(chariot, nr, nc));
                } else {
                    if (isEnemy(board, nr, nc, chariot.color)) {
                        moves.add(new Move(chariot, nr, nc));
                    }
                    break;
                }
                nr += d[0];
                nc += d[1];
            }
        }
        return moves;
    }

    public static List<Move> getCannonMoves(Board board, Piece cannon) {
        List<Move> moves = new ArrayList<>();
        int[][] dirs = {{0,1},{0,-1},{1,0},{-1,0}};
        for (int[] d : dirs) {
            int nr = cannon.row + d[0];
            int nc = cannon.col + d[1];
            boolean jumped = false;
            while (nr >= 0 && nr < Board.ROWS && nc >= 0 && nc < Board.COLS) {
                if (!jumped) {
                    if (isEmpty(board, nr, nc)) {
                        moves.add(new Move(cannon, nr, nc));
                    } else {
                        jumped = true;
                    }
                } else {
                    if (isEnemy(board, nr, nc, cannon.color)) {
                        moves.add(new Move(cannon, nr, nc));
                        break; // 吃完敌方棋子后停止
                    }
                    // 遇到己方棋子后停止搜索（空格子继续）
                    if (!isEmpty(board, nr, nc)) break;
                }
                nr += d[0];
                nc += d[1];
            }
        }
        return moves;
    }

    public static List<Move> getPawnMoves(Board board, Piece pawn) {
        List<Move> moves = new ArrayList<>();
        int forward = pawn.color == Color.RED ? -1 : 1;
        int nr = pawn.row + forward;
        if (nr >= 0 && nr < Board.ROWS) {
            if (isEmpty(board, nr, pawn.col) || isEnemy(board, nr, pawn.col, pawn.color)) {
                moves.add(new Move(pawn, nr, pawn.col));
            }
        }
        if (inRiver(pawn.color, pawn.row)) {
            int[] cols = {pawn.col - 1, pawn.col + 1};
            for (int nc : cols) {
                if (nc >= 0 && nc < Board.COLS) {
                    if (isEmpty(board, pawn.row, nc) || isEnemy(board, pawn.row, nc, pawn.color)) {
                        moves.add(new Move(pawn, pawn.row, nc));
                    }
                }
            }
        }
        return moves;
    }

    // === 主方法：根据棋子类型获取合法着法 ===

    public static List<Move> getLegalMoves(Board board, Piece piece) {
        if (piece == null) return List.of();
        return switch (piece.type) {
            case KING -> getKingMoves(board, piece);
            case ADVISOR -> getAdvisorMoves(board, piece);
            case ELEPHANT -> getElephantMoves(board, piece);
            case HORSE -> getHorseMoves(board, piece);
            case CHARIOT -> getChariotMoves(board, piece);
            case CANNON -> getCannonMoves(board, piece);
            case PAWN -> getPawnMoves(board, piece);
        };
    }

    // === 检测将帅对面 ===
    public static boolean isKingsFacing(Board board) {
        Piece redKing = null, blackKing = null;
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                Piece p = board.get(r, c);
                if (p != null && p.type == PieceType.KING) {
                    if (p.color == Color.RED) redKing = p;
                    else blackKing = p;
                }
            }
        }
        if (redKing == null || blackKing == null) return false;
        if (redKing.col != blackKing.col) return false;
        for (int r = blackKing.row + 1; r < redKing.row; r++) {
            if (board.get(r, redKing.col) != null) return false;
        }
        return true;
    }

    // === 过滤导致己方被将军的着法 ===
    public static List<Move> filterMovesCausingOwnCheck(Board board, List<Move> moves) {
        List<Move> filtered = new ArrayList<>();
        for (Move m : moves) {
            m.execute(board);
            boolean isCheck = isCheck(board, m.piece.color);
            m.undo(board);
            if (!isCheck) filtered.add(m);
        }
        return filtered;
    }

    // === 检测是否将军（从将帅位置反向扫描攻击源） ===
    public static boolean isCheck(Board board, Color color) {
        Piece king = null;
        outer:
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                Piece p = board.get(r, c);
                if (p != null && p.type == PieceType.KING && p.color == color) {
                    king = p;
                    break outer;
                }
            }
        }
        if (king == null) return true; // 将帅被吃了

        Color enemy = color.opposite();
        int kr = king.row;
        int kc = king.col;

        // 1. 直线：车（第一个棋子）、炮（第二个棋子）、将帅对面（第一个棋子为敌方将帅）
        int[][] dirs = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}};
        for (int[] d : dirs) {
            int r = kr + d[0];
            int c = kc + d[1];
            int seen = 0;
            boolean vertical = d[0] != 0;
            while (r >= 0 && r < Board.ROWS && c >= 0 && c < Board.COLS) {
                Piece p = board.get(r, c);
                if (p != null) {
                    if (seen == 0) {
                        if (p.color == enemy && p.type == PieceType.CHARIOT) return true;
                        if (vertical && p.color == enemy && p.type == PieceType.KING) return true;
                        seen = 1;
                    } else {
                        if (p.color == enemy && p.type == PieceType.CANNON) return true;
                        break;
                    }
                }
                r += d[0];
                c += d[1];
            }
        }

        // 2. 马：检查 8 个可能攻击将帅的马位及对应马腿
        int[][] horseOffsets = {{-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
                {1, -2}, {1, 2}, {2, -1}, {2, 1}};
        for (int[] o : horseOffsets) {
            int hr = kr + o[0];
            int hc = kc + o[1];
            if (hr < 0 || hr >= Board.ROWS || hc < 0 || hc >= Board.COLS) continue;
            Piece p = board.get(hr, hc);
            if (p == null || p.color != enemy || p.type != PieceType.HORSE) continue;
            int legRow = hr;
            int legCol = hc;
            if (Math.abs(o[0]) == 2) {
                legRow = hr + (kr - hr) / 2;
            } else {
                legCol = hc + (kc - hc) / 2;
            }
            if (board.get(legRow, legCol) == null) return true;
        }

        // 3. 兵/卒：正面与过河后的左右
        int enemyForward = enemy == Color.RED ? -1 : 1;
        int pawnRow = kr - enemyForward;
        if (pawnRow >= 0 && pawnRow < Board.ROWS) {
            Piece p = board.get(pawnRow, kc);
            if (p != null && p.color == enemy && p.type == PieceType.PAWN) return true;
        }
        if (inRiver(enemy, kr)) {
            for (int dc : new int[]{-1, 1}) {
                int pc = kc + dc;
                if (pc < 0 || pc >= Board.COLS) continue;
                Piece p = board.get(kr, pc);
                if (p != null && p.color == enemy && p.type == PieceType.PAWN) return true;
            }
        }

        // 士、象无法攻击到对方九宫内的将帅，无需检测
        return false;
    }

    // === 获取所有合法着法 ===
    public static List<Move> getAllLegalMoves(Board board, Color color) {
        List<Move> allMoves = new ArrayList<>();
        for (Piece p : board.getAllPieces(color)) {
            List<Move> moves = getLegalMoves(board, p);
            for (Move m : moves) {
                m.captured = board.get(m.toRow, m.toCol);
            }
            allMoves.addAll(moves);
        }
        return filterMovesCausingOwnCheck(board, allMoves);
    }
}
