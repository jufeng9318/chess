package com.chess.ai;

import com.chess.model.*;

import java.util.*;

/**
 * 中国象棋开局库
 * - 使用 Zobrist 哈希索引局面（含轮走方）
 * - 命中后校验候选着法在当前局面合法，非法/冲突返回 null 交由搜索处理
 * - 内置常见开局变化（中炮、屏风马、仙人指路、飞相局、过宫炮、起马局等）
 */
public class OpeningBook {

    // 局面哈希 -> 候选着法列表（每个着法带评分，分数高者优先）
    private final Map<Long, List<BookMove>> book = new HashMap<>();
    private final List<BookSample> samples = new ArrayList<>();
    private final Random random;
    private int rejectedLines = 0;

    public OpeningBook() {
        this(new Random());
    }

    public OpeningBook(long seed) {
        this(new Random(seed));
    }

    public OpeningBook(Random random) {
        this.random = random;
        initBook();
    }

    /** 查询开局库，返回最佳库着法，无合法库着法时返回 null */
    public Move findBookMove(Board board, Color color) {
        long hash = Zobrist.hash(board, color);
        List<BookMove> moves = book.get(hash);
        if (moves == null || moves.isEmpty()) return null;

        // 按评分排序，优先返回高分变化
        List<BookMove> sorted = new ArrayList<>(moves);
        sorted.sort((a, b) -> Integer.compare(b.score, a.score));

        // 从前1/3的高分变化中随机选择（增加多样性）
        int topCount = Math.max(1, sorted.size() / 3);
        BookMove bm = sorted.get(random.nextInt(topCount));

        return validateMove(board, color, bm.fromRow, bm.fromCol, bm.toRow, bm.toCol);
    }

    /** 校验着法在当前局面是否合法，合法则返回对应 Move，否则返回 null */
    private static Move validateMove(Board board, Color color,
                                     int fromRow, int fromCol, int toRow, int toCol) {
        Piece piece = board.get(fromRow, fromCol);
        if (piece == null || piece.color != color) return null;
        for (Move m : MoveValidator.getLegalMoves(board, piece)) {
            if (m.toRow == toRow && m.toCol == toCol) {
                m.execute(board);
                boolean legal = !MoveValidator.isCheck(board, color);
                m.undo(board);
                return legal ? m : null;
            }
        }
        return null;
    }

    // ===================== 初始化开局库 =====================

    private void initBook() {
        initCenterCannon();
        initPawnOpening();
        initElephantOpening();
        initHorseOpening();
        initPalaceCannonOpening();
        initSideRookOpening();
        initPawnAdvanceOpening();
        initAdvisorAndEdgeOpening();
    }

    /** 中炮开局（含屏风马、顺炮/列手炮、飞象、进卒、横车、进炮、反宫马等应对） */
    private void initCenterCannon() {
        for (String f : new String[]{"h7e7", "b7e7"}) {
            String otherAdv = f.equals("h7e7") ? "b7b3" : "h7h3";
            String otherAdv2 = f.equals("h7e7") ? "b7b5" : "h7h5";
            String otherFlat = f.equals("h7e7") ? "b7c7" : "h7h5";

            // 对屏风马
            addLine(f + " h0g2 h9g7 b0c2 a9a8", 100);
            addLine(f + " h0g2 h9g7 b0c2 i9i8", 98);
            addLine(f + " h0g2 h9g7 b0c2 g6g5", 96);
            addLine(f + " h0g2 h9g7 b0c2 c6c5", 94);
            addLine(f + " h0g2 h9g7 b0c2 e6e5", 93);
            addLine(f + " h0g2 h9g7 b0c2 " + otherAdv, 92);
            addLine(f + " h0g2 h9g7 b0c2 " + otherAdv2, 90);
            addLine(f + " h0g2 h9g7 b0c2 " + otherFlat, 89);
            addLine(f + " h0g2 h9g7 b0c2 d9e8", 88);
            addLine(f + " h0g2 h9g7 b0c2 f9e8", 87);
            addLine(f + " h0g2 h9g7 b0c2 e7f7", 86);
            addLine(f + " h0g2 h9g7 b0c2 e7d7", 85);
            addLine(f + " h0g2 b9c7 b0c2 h9g7", 95);
            addLine(f + " h0g2 b9c7 b0c2 a9a8", 91);
            addLine(f + " h0g2 b9c7 b0c2 i9i8", 90);
            addLine(f + " h0g2 b9c7 b0c2 g6g5", 89);
            addLine(f + " h0g2 b9c7 b0c2 c6c5", 87);
            addLine(f + " h0g2 b9c7 b0c2 e6e5", 86);
            addLine(f + " h0g2 b9c7 b0c2 " + otherAdv, 88);
            addLine(f + " h0g2 b9c7 b0c2 d9e8", 84);
            // 屏风马更深变化
            addLine(f + " h0g2 h9g7 b0c2 a9a8 a0a1", 97);
            addLine(f + " h0g2 h9g7 b0c2 a9a8 i0i1", 96);
            addLine(f + " h0g2 h9g7 b0c2 i9i8 i0i1", 95);
            addLine(f + " h0g2 h9g7 b0c2 g6g5 g3g4", 92);
            addLine(f + " h0g2 h9g7 b0c2 c6c5 c3c4", 90);
            addLine(f + " h0g2 h9g7 b0c2 e6e5 e3e4", 88);
            addLine(f + " h0g2 h9g7 b0c2 " + otherAdv + " g3g4", 86);

            // 对顺炮/列手炮
            addLine(f + " h2e2 h9g7 h0g2 b9c7", 92);
            addLine(f + " h2e2 h9g7 h0g2 a9a8", 88);
            addLine(f + " h2e2 h9g7 h0g2 g6g5", 86);
            addLine(f + " h2e2 b9c7 h0g2 h9g7", 90);
            addLine(f + " h2e2 b9c7 h0g2 i9i8", 84);
            addLine(f + " h2e2 h9g7 b0c2 b9c7", 89);
            addLine(f + " h2e2 b9c7 b0c2 h9g7", 87);
            addLine(f + " b2e2 h9g7 b0c2 b9c7", 90);
            addLine(f + " b2e2 h9g7 b0c2 a9a8", 86);
            addLine(f + " b2e2 b9c7 b0c2 h9g7", 88);
            addLine(f + " b2e2 b9c7 b0c2 i9i8", 84);

            // 对飞象
            addLine(f + " g0e2 h9g7 b0c2 b9c7", 86);
            addLine(f + " g0e2 h9g7 b0c2 a9a8", 84);
            addLine(f + " g0e2 b9c7 h0g2 h9g7", 84);
            addLine(f + " g0e2 h9g7 h0g2 b9c7", 85);
            addLine(f + " c0e2 h9g7 b0c2 b9c7", 84);
            addLine(f + " c0e2 b9c7 h0g2 h9g7", 82);
            addLine(f + " c0e2 h9g7 b0c2 a9a8", 83);

            // 对进卒
            addLine(f + " g3g4 h9g7 h0g2 b9c7", 86);
            addLine(f + " g3g4 b9c7 b0c2 h9g7", 84);
            addLine(f + " c3c4 h9g7 b0c2 b9c7", 84);
            addLine(f + " c3c4 b9c7 h0g2 h9g7", 82);
            addLine(f + " e3e4 h9g7 h0g2 b9c7", 82);
            addLine(f + " e3e4 b9c7 b0c2 h9g7", 80);

            // 对横车
            addLine(f + " a0a1 h9g7 b0c2 b9c7", 82);
            addLine(f + " a0a1 b9c7 h0g2 h9g7", 80);
            addLine(f + " i0i1 b9c7 h0g2 h9g7", 82);
            addLine(f + " i0i1 h9g7 b0c2 b9c7", 80);

            // 对进炮
            addLine(f + " b2b6 h9g7 h0g2 b9c7", 80);
            addLine(f + " b2b6 b9c7 b0c2 h9g7", 78);
            addLine(f + " h2h6 b9c7 b0c2 h9g7", 80);
            addLine(f + " h2h6 h9g7 b0c2 b9c7", 78);

            // 对单提马/边马
            addLine(f + " b0a2 h9g7 h0g2 b9c7", 78);
            addLine(f + " h0i2 b9c7 b0c2 h9g7", 78);

            // 对士角
            addLine(f + " d0e1 h9g7 b0c2 b9c7", 78);
            addLine(f + " f0e1 b9c7 h0g2 h9g7", 78);

            // 中炮后续变例
            addLine(f + " h0g2 h9g7 b0c2 a9a8 a0a1 e7f7", 84);
            addLine(f + " h0g2 h9g7 b0c2 a9a8 a0a1 e7e8", 83);
            addLine(f + " h0g2 h9g7 b0c2 a9a8 a0a1 " + otherAdv, 82);
            addLine(f + " h0g2 h9g7 b0c2 i9i8 i0i1 g6g5", 84);
            addLine(f + " h0g2 h9g7 b0c2 i9i8 i0i1 c6c5", 83);
        }
    }

    /** 仙人指路（兵七进一/兵三进一） */
    private void initPawnOpening() {
        for (String f : new String[]{"g6g5", "c6c5"}) {
            addLine(f + " b2b6 h9g7 b0c2 b9c7", 95);
            addLine(f + " b2b6 h9g7 b0c2 a9a8", 90);
            addLine(f + " b2b6 b9c7 b0c2 h9g7", 88);
            addLine(f + " h2h6 b9c7 h0g2 h9g7", 92);
            addLine(f + " h2h6 h9g7 b0c2 b9c7", 90);
            addLine(f + " g3g4 h9g7 b0c2 b9c7", 90);
            addLine(f + " g3g4 b9c7 h0g2 h9g7", 88);
            addLine(f + " c3c4 b9c7 h0g2 h9g7", 88);
            addLine(f + " c3c4 h9g7 b0c2 b9c7", 86);
            addLine(f + " h0g2 h9g7 b0c2 b9c7", 92);
            addLine(f + " h0g2 b9c7 b0c2 h9g7", 90);
            addLine(f + " b0c2 b9c7 h0g2 h9g7", 90);
            addLine(f + " b0c2 h9g7 h0g2 b9c7", 88);
            addLine(f + " g0e2 h9g7 b0c2 b9c7", 86);
            addLine(f + " c0e2 b9c7 h0g2 h9g7", 84);
            addLine(f + " h2e2 h9g7 b0c2 b9c7", 88);
            addLine(f + " b2e2 b9c7 h0g2 h9g7", 86);
            addLine(f + " a0a1 h9g7 b0c2 b9c7", 82);
            addLine(f + " i0i1 b9c7 h0g2 h9g7", 82);
            addLine(f + " h0g2 h9g7 b0c2 a9a8", 88);
            addLine(f + " b0c2 b9c7 h0g2 i9i8", 84);
        }
    }

    /** 飞相局（相七进五/相三进五） */
    private void initElephantOpening() {
        for (String f : new String[]{"g9e7", "c9e7"}) {
            addLine(f + " h0g2 h9g7 b0c2 b9c7", 88);
            addLine(f + " h0g2 b9c7 b0c2 h9g7", 86);
            addLine(f + " b0c2 b9c7 h0g2 h9g7", 86);
            addLine(f + " b0c2 h9g7 h0g2 b9c7", 84);
            addLine(f + " h2e2 h9g7 b0c2 b9c7", 84);
            addLine(f + " b2e2 b9c7 h0g2 h9g7", 82);
            addLine(f + " g0e2 h9g7 b0c2 b9c7", 80);
            addLine(f + " g0e2 h9g7 b0c2 a9a8", 78);
            addLine(f + " g3g4 h9g7 b0c2 b9c7", 82);
            addLine(f + " g3g4 b9c7 h0g2 h9g7", 80);
            addLine(f + " c3c4 b9c7 h0g2 h9g7", 80);
            addLine(f + " a0a1 h9g7 b0c2 b9c7", 78);
            addLine(f + " i0i1 b9c7 h0g2 h9g7", 78);
            addLine(f + " e3e4 h9g7 b0c2 b9c7", 76);
            addLine(f + " h0g2 h9g7 b0c2 a9a8", 82);
        }
    }

    /** 起马局（马二进三/马八进七） */
    private void initHorseOpening() {
        addLine("h9g7 g3g4 b9c7 h0g2 a9a8", 86);
        addLine("h9g7 g3g4 b9c7 h0g2 i9i8", 84);
        addLine("h9g7 h0g2 b9c7 b0c2 a9a8", 88);
        addLine("h9g7 h0g2 b9c7 b0c2 g6g5", 84);
        addLine("h9g7 b0c2 b9c7 h0g2 a9a8", 86);
        addLine("h9g7 b0c2 b9c7 h0g2 c6c5", 82);
        addLine("h9g7 c3c4 b9c7 b0c2 a9a8", 80);
        addLine("h9g7 h2e2 b9c7 b2b6 a9a8", 80);
        addLine("h9g7 b2b6 b9c7 b0c2 a9a8", 78);
        addLine("h9g7 g3g4 b9c7 b0c2 i9i8", 82);
        addLine("b9c7 c3c4 h9g7 b0c2 i9i8", 86);
        addLine("b9c7 c3c4 h9g7 b0c2 a9a8", 84);
        addLine("b9c7 h0g2 h9g7 b0c2 i9i8", 88);
        addLine("b9c7 h0g2 h9g7 b0c2 g6g5", 84);
        addLine("b9c7 b0c2 h9g7 h0g2 i9i8", 86);
        addLine("b9c7 b0c2 h9g7 h0g2 c6c5", 82);
        addLine("b9c7 g3g4 h9g7 h0g2 i9i8", 80);
        addLine("b9c7 h2e2 h9g7 b2b6 i9i8", 80);
        addLine("b9c7 b2b6 h9g7 b0c2 i9i8", 78);
        addLine("b9c7 g3g4 h9g7 b0c2 a9a8", 82);
    }

    /** 过宫炮/仕角炮 */
    private void initPalaceCannonOpening() {
        for (String f : new String[]{"h7d7", "b7d7", "h7f7", "b7f7"}) {
            addLine(f + " h0g2 h9g7 b0c2 a9a8", 88);
            addLine(f + " h0g2 b9c7 b0c2 h9g7", 86);
            addLine(f + " b0c2 b9c7 h0g2 h9g7", 86);
            addLine(f + " h0g2 b9c7 b0c2 g6g5", 84);
            addLine(f + " g3g4 h9g7 b0c2 b9c7", 82);
            addLine(f + " c3c4 b9c7 h0g2 h9g7", 82);
            addLine(f + " h2e2 h9g7 b0c2 b9c7", 80);
            addLine(f + " b2e2 b9c7 h0g2 h9g7", 80);
            addLine(f + " a0a1 h9g7 b0c2 b9c7", 78);
            addLine(f + " i0i1 b9c7 h0g2 h9g7", 78);
        }
    }

    /** 横车局（车九进一/车一进一） */
    private void initSideRookOpening() {
        for (String f : new String[]{"a9a8", "i9i8"}) {
            boolean left = f.equals("a9a8");
            String side = left ? "a8b8" : "i8h8";
            String side2 = left ? "a8f8" : "i8d8";
            addLine(f + " h0g2 h9g7 b0c2 " + side, 84);
            addLine(f + " h0g2 h9g7 b0c2 " + side2, 82);
            addLine(f + " b0c2 b9c7 h0g2 " + side, 82);
            addLine(f + " g3g4 h9g7 b0c2 " + side, 80);
            addLine(f + " c3c4 b9c7 h0g2 " + side, 80);
            addLine(f + " h2e2 h9g7 b0c2 " + side, 78);
            addLine(f + " h0g2 h9g7 b0c2 " + side + (left ? " a0a1" : " i0i1"), 86);
        }
    }

    /** 进兵局（兵一/九/五进一） */
    private void initPawnAdvanceOpening() {
        for (String f : new String[]{"a6a5", "i6i5", "e6e5"}) {
            addLine(f + " h0g2 h9g7 b0c2 a9a8", 78);
            addLine(f + " b0c2 b9c7 h0g2 h9g7", 78);
            addLine(f + " h2e2 h9g7 b0c2 b9c7", 76);
            addLine(f + " g3g4 h9g7 b0c2 b9c7", 76);
            addLine(f + " c3c4 b9c7 h0g2 h9g7", 76);
        }
    }

    /** 仕角与边马开局 */
    private void initAdvisorAndEdgeOpening() {
        for (String f : new String[]{"d9e8", "f9e8"}) {
            addLine(f + " h0g2 h9g7 b0c2 b9c7", 74);
            addLine(f + " b0c2 b9c7 h0g2 h9g7", 74);
            addLine(f + " h2e2 h9g7 b0c2 b9c7", 72);
            addLine(f + " g3g4 h9g7 b0c2 b9c7", 72);
        }
        for (String f : new String[]{"b9a7", "h9i7"}) {
            addLine(f + " h0g2 b7e7 b0c2 a9a8", 70);
            addLine(f + " b0c2 h7e7 h0g2 i9i8", 70);
            addLine(f + " g3g4 b7e7 h0g2 a9a8", 68);
        }
    }

    // ===================== 辅助方法 =====================

    /** 从初始局面模拟一条开局线路；遇到非法着法即截断该线路 */
    private void addLine(String line, int score) {
        Board board = new Board();
        board.init();
        Color side = Color.RED;
        String[] tokens = line.trim().split("\\s+");

        for (String token : tokens) {
            if (token.length() != 4) {
                rejectedLines++;
                return;
            }
            int fc = token.charAt(0) - 'a';
            int fr = token.charAt(1) - '0';
            int tc = token.charAt(2) - 'a';
            int tr = token.charAt(3) - '0';
            Move move = validateMove(board, side, fr, fc, tr, tc);
            if (move == null) {
                rejectedLines++;
                return;
            }
            long hash = Zobrist.hash(board, side);
            putMove(hash, new BookMove(fr, fc, tr, tc, score), board, side);
            move.execute(board);
            side = side.opposite();
        }
    }

    private void putMove(long hash, BookMove bm, Board board, Color side) {
        List<BookMove> list = book.computeIfAbsent(hash, k -> new ArrayList<>());
        for (int i = 0; i < list.size(); i++) {
            BookMove existing = list.get(i);
            if (existing.fromRow == bm.fromRow && existing.fromCol == bm.fromCol
                    && existing.toRow == bm.toRow && existing.toCol == bm.toCol) {
                if (bm.score > existing.score) {
                    list.set(i, bm);
                }
                return;
            }
        }
        list.add(bm);
        samples.add(new BookSample(FenCodec.format(board, side),
                bm.fromRow, bm.fromCol, bm.toRow, bm.toCol));
    }

    private static class BookMove {
        final int fromRow, fromCol, toRow, toCol;
        final int score;

        BookMove(int fromRow, int fromCol, int toRow, int toCol, int score) {
            this.fromRow = fromRow;
            this.fromCol = fromCol;
            this.toRow = toRow;
            this.toCol = toCol;
            this.score = score;
        }
    }

    /** 供测试校验库内所有着法合法性的样本 */
    static final class BookSample {
        final String fen;
        final int fromRow, fromCol, toRow, toCol;

        BookSample(String fen, int fromRow, int fromCol, int toRow, int toCol) {
            this.fen = fen;
            this.fromRow = fromRow;
            this.fromCol = fromCol;
            this.toRow = toRow;
            this.toCol = toCol;
        }
    }

    // ===================== 测试辅助（包可见） =====================

    int getEntryCount() {
        int count = 0;
        for (List<BookMove> list : book.values()) count += list.size();
        return count;
    }

    int getPositionCount() {
        return book.size();
    }

    int getRejectedLineCount() {
        return rejectedLines;
    }

    List<BookSample> getSamples() {
        return samples;
    }

    void clearForTest() {
        book.clear();
        samples.clear();
        rejectedLines = 0;
    }

    void putForTest(Board board, Color side, int fr, int fc, int tr, int tc) {
        putMove(Zobrist.hash(board, side), new BookMove(fr, fc, tr, tc, 999), board, side);
    }
}
