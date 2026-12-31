package com.chess.ai;

import com.chess.model.*;

import java.util.*;

/**
 * 中国象棋开局库 — Zobrist 哈希索引。
 * 构建时按真实合法着法逐层展开，保证库内所有着法在当前局面合法；
 * 查询命中后仍会再次校验合法性，非法或哈希冲突时返回 null 交由搜索处理。
 */
public class OpeningBook {

    private static final int MAX_BOOK_ENTRIES = 420;
    private static final int MAX_EXPANSION_PER_LEAF = 6;

    // Zobrist 哈希键
    private static final long[][][][] PIECE_KEYS = new long[10][9][7][2];
    private static final long SIDE_KEY;
    static {
        Random rng = new Random(20261231L);
        for (int r = 0; r < 10; r++)
            for (int c = 0; c < 9; c++)
                for (int t = 0; t < 7; t++)
                    for (int ci = 0; ci < 2; ci++)
                        PIECE_KEYS[r][c][t][ci] = rng.nextLong();
        SIDE_KEY = rng.nextLong();
    }

    private static final Map<Long, List<BookMove>> BOOK = new HashMap<>();
    private static final List<Entry> ALL_ENTRIES = new ArrayList<>();
    private static final Object LOCK = new Object();
    private static boolean initialized = false;
    private static int totalEntries = 0;

    private final Random random = new Random();

    public OpeningBook() {
        synchronized (LOCK) {
            if (!initialized) {
                BOOK.clear();
                ALL_ENTRIES.clear();
                totalEntries = 0;
                buildBook();
                initialized = true;
            }
        }
    }

    /** 查询开局库，返回最佳库着法，无则返回 null */
    public Move findBookMove(Board board, Color color) {
        long hash = computeHash(board, color);
        List<BookMove> candidates = BOOK.get(hash);
        if (candidates == null || candidates.isEmpty()) return null;

        List<Move> legal = MoveValidator.getAllLegalMoves(board, color);
        if (legal.isEmpty()) return null;

        List<ScoredMove> valid = new ArrayList<>();
        for (BookMove bm : candidates) {
            for (Move m : legal) {
                if (m.fromRow == bm.fromRow && m.fromCol == bm.fromCol
                        && m.toRow == bm.toRow && m.toCol == bm.toCol) {
                    valid.add(new ScoredMove(m, bm.score));
                    break;
                }
            }
        }
        if (valid.isEmpty()) return null;

        valid.sort((a, b) -> Integer.compare(b.score, a.score));
        int topCount = Math.max(1, valid.size() / 3);
        return valid.get(random.nextInt(topCount)).move;
    }

    /** 当前开局库条目数（场景测试 / 调试用） */
    public static int size() {
        int count = 0;
        for (List<BookMove> list : BOOK.values()) count += list.size();
        return count;
    }

    /** 所有入库条目快照（供单元测试校验合法性） */
    static List<Entry> allEntries() {
        return Collections.unmodifiableList(ALL_ENTRIES);
    }

    private static final class ScoredMove {
        final Move move;
        final int score;
        ScoredMove(Move move, int score) {
            this.move = move;
            this.score = score;
        }
    }

    static final class Entry {
        final Board board;
        final Color side;
        final BookMove move;

        Entry(Board board, Color side, BookMove move) {
            this.board = board;
            this.side = side;
            this.move = move;
        }
    }

    static final class BookMove {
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

    // ===================== 局面哈希 =====================

    private static long computeHash(Board board, Color side) {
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

    // ===================== 构建开局库 =====================

    private static final class Line {
        final int fr, fc, tr, tc, score;
        final List<Line> children = new ArrayList<>();

        Line(int fr, int fc, int tr, int tc, int score) {
            this.fr = fr;
            this.fc = fc;
            this.tr = tr;
            this.tc = tc;
            this.score = score;
        }

        Line then(Line... kids) {
            children.addAll(Arrays.asList(kids));
            return this;
        }
    }

    private static Line m(int fr, int fc, int tr, int tc, int score) {
        return new Line(fr, fc, tr, tc, score);
    }

    private static void buildBook() {
        Board initial = new Board();
        initial.init();

        addTree(initial, Color.RED,
                // ===== 红方：中炮 =====
                m(7, 1, 7, 4, 100).then(
                        // 黑：屏风马（马8进7）
                        m(0, 7, 2, 6, 100).then(
                                m(9, 7, 7, 6, 95).then(
                                        m(0, 1, 2, 2, 100).then(
                                                m(9, 0, 8, 0, 90),
                                                m(9, 8, 8, 8, 86),
                                                m(6, 6, 5, 6, 88),
                                                m(7, 7, 3, 7, 84)
                                        ),
                                        m(3, 6, 4, 6, 88).then(
                                                m(9, 0, 8, 0, 84),
                                                m(9, 8, 8, 8, 82),
                                                m(6, 6, 5, 6, 82)
                                        ),
                                        m(0, 2, 2, 4, 86).then(
                                                m(9, 0, 8, 0, 82),
                                                m(9, 8, 8, 8, 80),
                                                m(9, 1, 7, 2, 82)
                                        ),
                                        m(0, 0, 1, 0, 84).then(
                                                m(9, 8, 8, 8, 80),
                                                m(6, 6, 5, 6, 82),
                                                m(9, 1, 7, 2, 80)
                                        )
                                ),
                                m(9, 1, 7, 2, 92).then(
                                        m(0, 1, 2, 2, 96).then(
                                                m(9, 0, 8, 0, 86),
                                                m(9, 8, 8, 8, 84),
                                                m(6, 2, 5, 2, 86)
                                        ),
                                        m(3, 6, 4, 6, 86).then(
                                                m(9, 0, 8, 0, 82),
                                                m(6, 6, 5, 6, 82),
                                                m(9, 8, 8, 8, 82)
                                        ),
                                        m(0, 2, 2, 4, 84).then(
                                                m(9, 0, 8, 0, 80),
                                                m(6, 6, 5, 6, 80)
                                        )
                                ),
                                m(6, 6, 5, 6, 88).then(
                                        m(2, 1, 6, 1, 90).then(
                                                m(9, 1, 7, 2, 86),
                                                m(9, 7, 7, 6, 84)
                                        ),
                                        m(2, 7, 6, 7, 88).then(
                                                m(9, 1, 7, 2, 84),
                                                m(9, 7, 7, 6, 82)
                                        ),
                                        m(0, 1, 2, 2, 86).then(
                                                m(9, 7, 7, 6, 84),
                                                m(9, 1, 7, 2, 82),
                                                m(9, 0, 8, 0, 80)
                                        )
                                ),
                                m(9, 0, 8, 0, 86).then(
                                        m(0, 0, 1, 0, 90),
                                        m(0, 8, 1, 8, 86),
                                        m(0, 1, 2, 2, 88)
                                ),
                                m(7, 7, 3, 7, 86).then(
                                        m(0, 1, 2, 2, 88),
                                        m(3, 6, 4, 6, 84),
                                        m(0, 2, 2, 4, 80)
                                )
                        ),
                        // 黑：反宫马/正马（马2进3）
                        m(0, 1, 2, 2, 98).then(
                                m(9, 7, 7, 6, 92).then(
                                        m(0, 7, 2, 6, 96).then(
                                                m(9, 0, 8, 0, 85),
                                                m(6, 6, 5, 6, 85),
                                                m(9, 1, 7, 2, 84)
                                        ),
                                        m(3, 6, 4, 6, 86).then(
                                                m(9, 1, 7, 2, 82),
                                                m(9, 0, 8, 0, 80)
                                        ),
                                        m(0, 6, 2, 4, 82).then(
                                                m(9, 0, 8, 0, 80),
                                                m(9, 1, 7, 2, 80)
                                        )
                                ),
                                m(9, 1, 7, 2, 90).then(
                                        m(0, 7, 2, 6, 94).then(
                                                m(9, 0, 8, 0, 84),
                                                m(6, 6, 5, 6, 84)
                                        ),
                                        m(3, 6, 4, 6, 84).then(
                                                m(6, 6, 5, 6, 80),
                                                m(9, 0, 8, 0, 80)
                                        )
                                ),
                                m(6, 6, 5, 6, 86).then(
                                        m(2, 7, 6, 7, 86).then(
                                                m(9, 7, 7, 6, 82),
                                                m(9, 1, 7, 2, 82)
                                        ),
                                        m(0, 7, 2, 6, 84).then(
                                                m(9, 7, 7, 6, 82),
                                                m(9, 1, 7, 2, 80)
                                        )
                                )
                        ),
                        // 黑：列手炮（炮8平5）
                        m(2, 7, 2, 4, 92).then(
                                m(9, 7, 7, 6, 90).then(
                                        m(0, 7, 2, 6, 88),
                                        m(0, 1, 2, 2, 88),
                                        m(3, 6, 4, 6, 84)
                                ),
                                m(9, 1, 7, 2, 88).then(
                                        m(0, 7, 2, 6, 86),
                                        m(0, 1, 2, 2, 86),
                                        m(3, 6, 4, 6, 82)
                                ),
                                m(6, 6, 5, 6, 88).then(
                                        m(0, 7, 2, 6, 84),
                                        m(0, 1, 2, 2, 84),
                                        m(0, 0, 1, 0, 80)
                                ),
                                m(9, 0, 8, 0, 86).then(
                                        m(0, 0, 1, 0, 84),
                                        m(0, 8, 1, 8, 82)
                                ),
                                m(7, 7, 3, 7, 84).then(
                                        m(0, 1, 2, 2, 84),
                                        m(0, 7, 2, 6, 82)
                                )
                        ),
                        // 黑：进卒（卒7进1）
                        m(3, 6, 4, 6, 88).then(
                                m(9, 7, 7, 6, 88).then(
                                        m(0, 7, 2, 6, 86),
                                        m(0, 1, 2, 2, 86),
                                        m(0, 0, 1, 0, 82)
                                ),
                                m(9, 1, 7, 2, 86).then(
                                        m(0, 7, 2, 6, 84),
                                        m(0, 1, 2, 2, 84)
                                ),
                                m(6, 6, 5, 6, 84).then(
                                        m(0, 7, 2, 6, 82),
                                        m(0, 1, 2, 2, 82)
                                )
                        ),
                        // 黑：飞象（象3进5）
                        m(0, 2, 2, 4, 84).then(
                                m(9, 7, 7, 6, 86).then(
                                        m(0, 7, 2, 6, 84),
                                        m(0, 1, 2, 2, 84)
                                ),
                                m(9, 1, 7, 2, 84).then(
                                        m(0, 7, 2, 6, 82),
                                        m(0, 1, 2, 2, 82)
                                ),
                                m(6, 6, 5, 6, 82).then(
                                        m(0, 7, 2, 6, 80),
                                        m(0, 1, 2, 2, 80)
                                )
                        ),
                        // 黑：横车（车9进1）
                        m(0, 0, 1, 0, 86).then(
                                m(9, 7, 7, 6, 86).then(
                                        m(0, 1, 2, 2, 84),
                                        m(0, 7, 2, 6, 84)
                                ),
                                m(9, 1, 7, 2, 84).then(
                                        m(0, 1, 2, 2, 82),
                                        m(0, 7, 2, 6, 82)
                                )
                        )
                ),

                // ===== 红方：炮八平五 =====
                m(7, 7, 7, 4, 100).then(
                        m(0, 1, 2, 2, 96).then(
                                m(9, 1, 7, 2, 90).then(
                                        m(0, 7, 2, 6, 92),
                                        m(3, 2, 4, 2, 84),
                                        m(0, 2, 2, 4, 82)
                                ),
                                m(9, 7, 7, 6, 88).then(
                                        m(0, 7, 2, 6, 90),
                                        m(3, 6, 4, 6, 84)
                                ),
                                m(6, 2, 5, 2, 86).then(
                                        m(0, 7, 2, 6, 88),
                                        m(0, 2, 2, 4, 82)
                                )
                        ),
                        m(0, 7, 2, 6, 96).then(
                                m(9, 1, 7, 2, 90).then(
                                        m(0, 1, 2, 2, 92),
                                        m(3, 6, 4, 6, 84)
                                ),
                                m(9, 7, 7, 6, 88).then(
                                        m(0, 1, 2, 2, 90),
                                        m(3, 6, 4, 6, 84)
                                ),
                                m(6, 6, 5, 6, 86).then(
                                        m(0, 1, 2, 2, 88),
                                        m(0, 2, 2, 4, 82)
                                )
                        ),
                        m(2, 1, 2, 4, 90).then(
                                m(9, 1, 7, 2, 88),
                                m(9, 7, 7, 6, 88),
                                m(6, 6, 5, 6, 84)
                        ),
                        m(3, 2, 4, 2, 86).then(
                                m(9, 1, 7, 2, 86),
                                m(9, 7, 7, 6, 86),
                                m(6, 6, 5, 6, 82)
                        )
                ),

                // ===== 红方：仙人指路（兵七进一 / 兵三进一）=====
                m(6, 6, 5, 6, 88).then(
                        m(2, 1, 6, 1, 92).then(
                                m(9, 7, 7, 6, 88).then(
                                        m(0, 7, 2, 6, 86),
                                        m(0, 1, 2, 2, 86)
                                ),
                                m(9, 1, 7, 2, 86).then(
                                        m(0, 1, 2, 2, 84),
                                        m(0, 7, 2, 6, 84)
                                ),
                                m(7, 1, 7, 4, 82).then(
                                        m(0, 7, 2, 6, 82),
                                        m(0, 1, 2, 2, 82)
                                )
                        ),
                        m(0, 7, 2, 6, 90).then(
                                m(9, 7, 7, 6, 88).then(
                                        m(0, 1, 2, 2, 86),
                                        m(2, 1, 2, 4, 84)
                                ),
                                m(9, 1, 7, 2, 88).then(
                                        m(0, 1, 2, 2, 86),
                                        m(0, 2, 2, 4, 82)
                                ),
                                m(7, 1, 7, 4, 86).then(
                                        m(0, 1, 2, 2, 86),
                                        m(3, 6, 4, 6, 82)
                                )
                        ),
                        m(2, 7, 6, 7, 88).then(
                                m(9, 1, 7, 2, 86),
                                m(9, 7, 7, 6, 86),
                                m(7, 1, 7, 4, 84)
                        ),
                        m(0, 1, 2, 2, 88).then(
                                m(9, 7, 7, 6, 86),
                                m(9, 1, 7, 2, 86),
                                m(9, 0, 8, 0, 82)
                        ),
                        m(0, 2, 2, 4, 82).then(
                                m(9, 7, 7, 6, 84),
                                m(9, 1, 7, 2, 84)
                        )
                ),
                m(6, 2, 5, 2, 88).then(
                        m(2, 7, 6, 7, 92).then(
                                m(9, 1, 7, 2, 88).then(
                                        m(0, 7, 2, 6, 86),
                                        m(0, 1, 2, 2, 86)
                                ),
                                m(9, 7, 7, 6, 86).then(
                                        m(0, 7, 2, 6, 84),
                                        m(0, 1, 2, 2, 84)
                                ),
                                m(9, 0, 8, 0, 82).then(
                                        m(0, 1, 2, 2, 82),
                                        m(0, 7, 2, 6, 80)
                                )
                        ),
                        m(0, 1, 2, 2, 88).then(
                                m(9, 1, 7, 2, 86),
                                m(9, 7, 7, 6, 86),
                                m(7, 7, 7, 4, 84)
                        ),
                        m(0, 7, 2, 6, 86).then(
                                m(9, 1, 7, 2, 84),
                                m(9, 7, 7, 6, 84)
                        )
                ),

                // ===== 红方：飞相局 =====
                m(9, 2, 7, 4, 78).then(
                        m(0, 2, 2, 4, 80).then(
                                m(9, 1, 7, 2, 84),
                                m(9, 7, 7, 6, 84),
                                m(6, 6, 5, 6, 80)
                        ),
                        m(0, 7, 2, 6, 80).then(
                                m(9, 1, 7, 2, 82),
                                m(9, 7, 7, 6, 82)
                        ),
                        m(0, 1, 2, 2, 80).then(
                                m(9, 1, 7, 2, 82),
                                m(6, 6, 5, 6, 80)
                        )
                ),
                m(9, 6, 7, 4, 78).then(
                        m(0, 6, 2, 4, 80).then(
                                m(9, 7, 7, 6, 84),
                                m(9, 1, 7, 2, 84)
                        ),
                        m(0, 7, 2, 6, 80).then(
                                m(9, 7, 7, 6, 82),
                                m(9, 1, 7, 2, 82)
                        ),
                        m(0, 1, 2, 2, 80).then(
                                m(9, 7, 7, 6, 82),
                                m(6, 6, 5, 6, 80)
                        )
                ),

                // ===== 红方：起马局 =====
                m(9, 1, 7, 2, 86).then(
                        m(0, 7, 2, 6, 86).then(
                                m(9, 7, 7, 6, 86),
                                m(6, 6, 5, 6, 82),
                                m(9, 8, 8, 8, 82)
                        ),
                        m(0, 1, 2, 2, 86).then(
                                m(9, 7, 7, 6, 84),
                                m(7, 7, 7, 4, 84)
                        ),
                        m(3, 6, 4, 6, 82).then(
                                m(9, 7, 7, 6, 82),
                                m(7, 7, 7, 4, 82)
                        )
                ),
                m(9, 7, 7, 6, 86).then(
                        m(0, 1, 2, 2, 86).then(
                                m(9, 1, 7, 2, 86),
                                m(6, 6, 5, 6, 82)
                        ),
                        m(0, 7, 2, 6, 84).then(
                                m(9, 1, 7, 2, 84),
                                m(7, 1, 7, 4, 84)
                        ),
                        m(3, 2, 4, 2, 82).then(
                                m(9, 1, 7, 2, 82),
                                m(7, 1, 7, 4, 82)
                        )
                ),

                // ===== 红方：横车局 =====
                m(9, 0, 8, 0, 68).then(
                        m(0, 0, 1, 0, 72).then(
                                m(9, 8, 8, 8, 72),
                                m(6, 6, 5, 6, 74)
                        ),
                        m(0, 7, 2, 6, 72).then(
                                m(9, 8, 8, 8, 72),
                                m(6, 6, 5, 6, 74)
                        ),
                        m(3, 6, 4, 6, 70).then(
                                m(9, 8, 8, 8, 70),
                                m(6, 6, 5, 6, 72)
                        )
                ),
                m(9, 8, 8, 8, 68).then(
                        m(0, 8, 1, 8, 72).then(
                                m(9, 0, 8, 0, 72),
                                m(6, 6, 5, 6, 74)
                        ),
                        m(0, 1, 2, 2, 72).then(
                                m(9, 0, 8, 0, 72),
                                m(6, 2, 5, 2, 74)
                        ),
                        m(3, 2, 4, 2, 70).then(
                                m(9, 0, 8, 0, 70),
                                m(6, 2, 5, 2, 72)
                        )
                ),

                // ===== 红方：其他常见首着 =====
                m(6, 4, 5, 4, 58),
                m(6, 0, 5, 0, 45),
                m(6, 8, 5, 8, 45),
                m(7, 1, 3, 1, 60),
                m(7, 7, 3, 7, 60),
                m(9, 3, 8, 4, 40),
                m(9, 5, 8, 4, 40)
        );
    }

    private static void addTree(Board board, Color side, Line... branches) {
        for (Line ln : branches) {
            List<Move> legal = MoveValidator.getAllLegalMoves(board, side);
            Move legalMove = null;
            for (Move mm : legal) {
                if (mm.fromRow == ln.fr && mm.fromCol == ln.fc
                        && mm.toRow == ln.tr && mm.toCol == ln.tc) {
                    legalMove = mm;
                    break;
                }
            }
            if (legalMove == null) {
                throw new IllegalStateException("开局库数据非法着法: " + coord(ln)
                        + " side=" + side);
            }
            addEntry(board, side, new BookMove(ln.fr, ln.fc, ln.tr, ln.tc, ln.score));

            legalMove.execute(board);
            Color next = side.opposite();
            if (!ln.children.isEmpty()) {
                addTree(board, next, ln.children.toArray(new Line[0]));
            } else {
                addExpansionMoves(board, next, ln.score);
            }
            legalMove.undo(board);
        }
    }

    private static void addExpansionMoves(Board board, Color side, int baseScore) {
        if (totalEntries >= MAX_BOOK_ENTRIES) return;
        List<Move> legal = MoveValidator.getAllLegalMoves(board, side);
        List<Move> candidates = new ArrayList<>();
        for (Move mv : legal) {
            if (mv.piece.type == PieceType.KING) continue;
            if (mv.captured != null) continue; // 开局阶段扩展避免吃子线
            candidates.add(mv);
        }
        candidates.sort((a, b) -> expansionScore(b) - expansionScore(a));
        int limit = Math.min(MAX_EXPANSION_PER_LEAF, candidates.size());
        for (int i = 0; i < limit && totalEntries < MAX_BOOK_ENTRIES; i++) {
            Move mv = candidates.get(i);
            int score = Math.max(30, baseScore - 12 - i * 3);
            addEntry(board, side, new BookMove(mv.fromRow, mv.fromCol, mv.toRow, mv.toCol, score));
        }
    }

    private static int expansionScore(Move m) {
        int pieceScore = switch (m.piece.type) {
            case CHARIOT -> 60;
            case HORSE -> 58;
            case CANNON -> 56;
            case PAWN -> 54;
            case ADVISOR, ELEPHANT -> 40;
            default -> 0;
        };
        // 优先向前推进/靠中路的着法
        int forward = m.piece.color == Color.RED ? (m.fromRow - m.toRow) : (m.toRow - m.fromRow);
        int center = 4 - Math.abs(m.toCol - 4);
        return pieceScore + forward * 3 + center;
    }

    private static void addEntry(Board board, Color side, BookMove bm) {
        long hash = computeHash(board, side);
        List<BookMove> list = BOOK.computeIfAbsent(hash, k -> new ArrayList<>());
        for (int i = 0; i < list.size(); i++) {
            BookMove old = list.get(i);
            if (old.fromRow == bm.fromRow && old.fromCol == bm.fromCol
                    && old.toRow == bm.toRow && old.toCol == bm.toCol) {
                if (bm.score <= old.score) return;
                list.set(i, bm);
                return;
            }
        }
        list.add(bm);
        ALL_ENTRIES.add(new Entry(board.copy(), side, bm));
        totalEntries++;
    }

    private static String coord(Line ln) {
        return "(" + ln.fr + "," + ln.fc + ")->(" + ln.tr + "," + ln.tc + ")";
    }
}
