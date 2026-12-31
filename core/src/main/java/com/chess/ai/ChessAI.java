package com.chess.ai;

import com.chess.model.*;
import java.util.*;

/**
 * 中国象棋 AI — 单线程搜索实现
 *
 * 核心特性：
 * 1. 迭代加深 Alpha-Beta（Negamax）+ PVS + LMR
 * 2. 置换表（Zobrist 哈希、ALPHA/BETA/EXACT、将杀分按 ply 调整）
 * 3. Killer / History 启发式排序
 * 4. 静态搜索（仅搜索合法着法；被将军时搜索全部解将着法）
 * 5. 期望窗口（Aspiration Window）
 * 6. 难度配置来自 {@link Difficulty}（深度、软/硬时限、拟人失误策略）
 */
public class ChessAI {
    private static final int MATE_BASE = 90000;
    private static final int MATE_PLY_STEP = 50;
    private static final int MATE_THRESHOLD = 89000;
    private static final int INF = 1_000_000;

    public static final int DEFAULT_TT_SIZE = 1 << 20;
    public static final int TT_ENTRY_BYTES = 8 + 4 + 1 + 1;
    private static final int MIN_TT_SIZE = 1 << 12;
    private static final int MAX_TT_SIZE = 1 << 22;

    private final Difficulty difficulty;
    private final int maxDepth;
    private final double mistakeRate;
    private final Evaluator evaluator = new Evaluator();
    private final OpeningBook openingBook = new OpeningBook();
    private final Random random;

    private int nodesSearched = 0;
    private long searchStartMs = System.currentTimeMillis();
    private long softTimeLimitMs;
    private long hardTimeLimitMs;

    // Zobrist 哈希（包含位置与轮走方信息）
    private static final long[][][][] PIECE_KEYS = new long[10][9][7][2];
    private static final long SIDE_KEY;
    static {
        Random rng = new Random(42);
        for (int r = 0; r < 10; r++)
            for (int c = 0; c < 9; c++)
                for (int t = 0; t < 7; t++)
                    for (int ci = 0; ci < 2; ci++)
                        PIECE_KEYS[r][c][t][ci] = rng.nextLong();
        SIDE_KEY = rng.nextLong();
    }

    // 置换表（定长数组）
    private static final long TT_EMPTY = Long.MAX_VALUE;
    private static final int TT_MISS = Integer.MIN_VALUE;
    private static final int TT_ALPHA = 0, TT_BETA = 1, TT_EXACT = 2;
    private final int ttSize;
    private final int ttMask;
    private final long[] ttHash;
    private final int[]  ttScore;
    private final byte[] ttDepth;
    private final byte[] ttType;

    // History Heuristic（每个格子一个分数）
    private final int[] historyRed   = new int[90];
    private final int[] historyBlack = new int[90];

    // Killer moves [ply][2]
    private final Move[][] killers = new Move[128][2];

    private Move lastBestMove = null;
    private int lastBestScore = Integer.MIN_VALUE + 1;

    public ChessAI(Difficulty difficulty) {
        this(difficulty, false, DEFAULT_TT_SIZE, new Random(), true);
    }

    public ChessAI(Difficulty difficulty, boolean web) {
        this(difficulty, web, DEFAULT_TT_SIZE, new Random(), true);
    }

    /** 固定随机种子构造（便于测试 EASY 拟人失误） */
    public ChessAI(Difficulty difficulty, long seed) {
        this(difficulty, false, DEFAULT_TT_SIZE, new Random(seed), true);
    }

    /** 可配置置换表大小（并行搜索子实例使用） */
    public ChessAI(Difficulty difficulty, boolean web, int ttSize) {
        this(difficulty, web, ttSize, new Random(), true);
    }

    private ChessAI(Difficulty difficulty, boolean web, int ttSize, Random random, boolean allowMistakes) {
        Difficulty d = difficulty == null ? Difficulty.MEDIUM : difficulty;
        this.difficulty = d;
        this.maxDepth = d.maxDepth;
        this.mistakeRate = allowMistakes ? d.mistakeRate : 0.0;
        this.random = random;
        this.softTimeLimitMs = d.softLimitMs(web);
        this.hardTimeLimitMs = Math.max(this.softTimeLimitMs, d.hardTimeLimitMs);

        this.ttSize = normalizeTtSize(ttSize);
        this.ttMask = this.ttSize - 1;
        this.ttHash = new long[this.ttSize];
        this.ttScore = new int[this.ttSize];
        this.ttDepth = new byte[this.ttSize];
        this.ttType = new byte[this.ttSize];
        Arrays.fill(this.ttHash, TT_EMPTY);
    }

    /** 分析/自定义深度用途：指定最大深度与默认难度标签（不做拟人失误） */
    public ChessAI(int depth) {
        this.difficulty = Difficulty.EASY;
        this.maxDepth = Math.max(1, depth);
        this.mistakeRate = 0.0;
        this.random = new Random();
        this.softTimeLimitMs = Difficulty.HARD.softTimeLimitMs;
        this.hardTimeLimitMs = Difficulty.HARD.hardTimeLimitMs;

        this.ttSize = DEFAULT_TT_SIZE;
        this.ttMask = this.ttSize - 1;
        this.ttHash = new long[this.ttSize];
        this.ttScore = new int[this.ttSize];
        this.ttDepth = new byte[this.ttSize];
        this.ttType = new byte[this.ttSize];
        Arrays.fill(this.ttHash, TT_EMPTY);
    }

    private static int normalizeTtSize(int size) {
        int s = Math.max(MIN_TT_SIZE, size);
        if ((s & (s - 1)) == 0) return Math.min(s, MAX_TT_SIZE);
        int p = Integer.highestOneBit(s);
        int next = p >= (MAX_TT_SIZE >> 1) ? MAX_TT_SIZE : p * 2;
        return Math.min(next, MAX_TT_SIZE);
    }

    /** 设置单次搜索软时限（毫秒），用于分析等场景 */
    public void setSoftTimeLimitMs(long ms) {
        this.softTimeLimitMs = Math.max(50, ms);
        this.hardTimeLimitMs = Math.max(this.hardTimeLimitMs, this.softTimeLimitMs);
    }

    public int getLastBestScore() {
        return lastBestScore;
    }

    public Difficulty getDifficulty() { return difficulty; }
    public int getMaxDepth()          { return maxDepth; }
    public long getSoftTimeLimitMs()  { return softTimeLimitMs; }
    public long getHardTimeLimitMs()  { return hardTimeLimitMs; }
    public int getTtSize()            { return ttSize; }
    public int getTtBytes()           { return ttSize * TT_ENTRY_BYTES; }
    public int getNodesSearched()     { return nodesSearched; }

    /** 单线程搜索最佳着法（Web 端直接使用；桌面端并行版本见 ParallelChessAI） */
    public Move getBestMove(Board board, Color color) {
        beginSearch();

        // 优先查询开局库
        Move bookMove = findBookMove(board, color);
        if (bookMove != null) {
            System.out.println("[AI] Book move: " + bookMove);
            lastBestMove = bookMove;
            lastBestScore = evaluateFor(board, color);
            return bookMove;
        }

        List<Move> rootMoves = orderedRootMoves(board, color);
        if (rootMoves.isEmpty()) return null;

        return getBestMoveSingle(board, color, rootMoves);
    }

    /** 初始化一次搜索的计时与启发式数据；并行搜索时由外层统一调用 */
    public void beginSearch() {
        nodesSearched = 0;
        searchStartMs = System.currentTimeMillis();
        Arrays.fill(historyRed,   0);
        Arrays.fill(historyBlack, 0);
        for (Move[] k : killers) {
            k[0] = null;
            k[1] = null;
        }
    }

    /** 查询开局库着法 */
    public Move findBookMove(Board board, Color color) {
        return openingBook.findBookMove(board, color);
    }

    /** 生成按 MVV-LVA 排序的根着法，并把上一层最佳着法提前 */
    public List<Move> orderedRootMoves(Board board, Color color) {
        List<Move> rootMoves = MoveValidator.getAllLegalMoves(board, color);
        if (rootMoves.isEmpty()) return rootMoves;

        rootMoves.sort((a, b) -> mvvScore(b) - mvvScore(a));

        if (lastBestMove != null) {
            for (int i = 0; i < rootMoves.size(); i++) {
                Move m = rootMoves.get(i);
                if (sameCoords(m, lastBestMove)) {
                    rootMoves.remove(i);
                    rootMoves.add(0, m);
                    break;
                }
            }
        }
        return rootMoves;
    }

    private static boolean sameCoords(Move a, Move b) {
        return a.fromRow == b.fromRow && a.fromCol == b.fromCol
                && a.toRow == b.toRow && a.toCol == b.toCol;
    }

    private static final class RootResult {
        final Move bestMove;
        final int score;
        final int[] scores;
        final boolean completed;

        RootResult(Move bestMove, int score, int[] scores, boolean completed) {
            this.bestMove = bestMove;
            this.score = score;
            this.scores = scores;
            this.completed = completed;
        }
    }

    /** 单线程搜索（给定已排序根着法） */
    private Move getBestMoveSingle(Board board, Color color, List<Move> rootMoves) {
        Move bestMove = rootMoves.get(0);
        int bestScore = Integer.MIN_VALUE + 1;
        int completedDepth = 0;
        int[] rootScores = new int[rootMoves.size()];
        Arrays.fill(rootScores, Integer.MIN_VALUE + 1);

        int startDepth = 1;
        for (int depth = startDepth; depth <= maxDepth; depth++) {
            if (timeOut()) break;

            boolean useAspiration = completedDepth > 0;
            int window = depth >= 6 ? 25 : 50;
            int alphaBound = useAspiration ? Math.max(-INF, bestScore - window) : -INF;
            int betaBound  = useAspiration ? Math.min( INF, bestScore + window) :  INF;

            RootResult rr = searchRoot(board, color, rootMoves, depth, alphaBound, betaBound);
            if (!rr.completed) break;

            // 期望窗口失败时扩大为全窗口重搜
            if (useAspiration && (rr.score <= alphaBound || rr.score >= betaBound)) {
                if (timeOut()) break;
                rr = searchRoot(board, color, rootMoves, depth, -INF, INF);
                if (!rr.completed) break;
            }

            if (rr.bestMove != null) {
                bestScore = rr.score;
                bestMove = rr.bestMove;
                completedDepth = depth;
                rootScores = rr.scores;

                // 最佳着法提前，下一轮优先搜索（分数数组同步移动，保持与根着法对齐）
                for (int i = 0; i < rootMoves.size(); i++) {
                    if (sameCoords(rootMoves.get(i), bestMove)) {
                        if (i > 0) {
                            Move m = rootMoves.remove(i);
                            rootMoves.add(0, m);
                            int sc = rootScores[i];
                            System.arraycopy(rootScores, 0, rootScores, 1, i);
                            rootScores[0] = sc;
                        }
                        break;
                    }
                }
            }
        }

        // EASY/MEDIUM 拟人失误：按概率从靠前的候选中选择次优着法
        if (mistakeRate > 0 && rootMoves.size() > 1 && random.nextDouble() < mistakeRate) {
            bestMove = pickSuboptimal(rootMoves, rootScores, bestMove);
        }

        finishSearch(bestMove, bestScore, completedDepth);
        return bestMove;
    }

    /** 根节点指定深度搜索（PVS），返回最佳着法与各根着法分数 */
    private RootResult searchRoot(Board board, Color color, List<Move> rootMoves,
                                  int depth, int alpha, int beta) {
        int[] scores = new int[rootMoves.size()];
        Arrays.fill(scores, Integer.MIN_VALUE + 1);
        Move localBestMove = null;
        int localBest = Integer.MIN_VALUE + 1;
        int curAlpha = alpha;
        boolean first = true;

        for (int i = 0; i < rootMoves.size(); i++) {
            if (timeOut()) return new RootResult(localBestMove, localBest, scores, false);
            Move move = rootMoves.get(i);

            move.execute(board);
            int score;
            if (first) {
                score = -alphaBeta(board, depth - 1, -beta, -curAlpha, color.opposite(), 1);
            } else {
                score = -alphaBeta(board, depth - 1, -curAlpha - 1, -curAlpha,
                        color.opposite(), 1);
                if (score > curAlpha && score < beta) {
                    score = -alphaBeta(board, depth - 1, -beta, -curAlpha,
                            color.opposite(), 1);
                }
            }
            move.undo(board);
            first = false;

            if (timeOut()) return new RootResult(localBestMove, localBest, scores, false);

            scores[i] = score;
            if (score > localBest) {
                localBest = score;
                localBestMove = move;
            }
            if (score > curAlpha) curAlpha = score;
        }
        return new RootResult(localBestMove, localBest, scores, localBestMove != null);
    }

    /** 从靠前的候选中挑选次优着法（EASY/MEDIUM 拟人失误） */
    Move pickSuboptimal(List<Move> rootMoves, int[] scores, Move bestMove) {
        int n = rootMoves.size();
        if (n <= 1) return bestMove;

        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        final int[] s = scores;
        Arrays.sort(order, (a, b) -> Integer.compare(s[b], s[a]));

        int topN = Math.min(Math.max(2, difficulty.randomTopN), n);
        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < topN; i++) {
            int idx = order[i];
            if (!sameCoords(rootMoves.get(idx), bestMove)) candidates.add(idx);
        }
        if (candidates.isEmpty()) return bestMove;
        return rootMoves.get(candidates.get(random.nextInt(candidates.size())));
    }

    /** 搜索结果（着法 + 分数），供外部并行搜索合并结果使用 */
    public static final class MoveScore {
        public final Move move;
        public final int score;
        public final int nodes;
        public MoveScore(Move move, int score) {
            this(move, score, 0);
        }
        public MoveScore(Move move, int score, int nodes) {
            this.move = move;
            this.score = score;
            this.nodes = nodes;
        }
    }

    protected void addNodesSearched(int nodes) {
        this.nodesSearched += nodes;
    }

    /**
     * 在给定根着法子集上做单线程迭代加深搜索。
     * 供桌面端并行搜索把根着法分组后调用。
     */
    public MoveScore searchRootSubset(Board board, Color color, List<Move> rootMoves) {
        if (rootMoves.isEmpty()) return new MoveScore(null, Integer.MIN_VALUE + 1);

        Move bestMove = rootMoves.get(0);
        int bestScore = Integer.MIN_VALUE + 1;
        int startDepth = 1;

        for (int depth = startDepth; depth <= maxDepth; depth++) {
            if (timeOut()) break;
            sortMoves(rootMoves, color, 0);

            RootResult rr = searchRoot(board, color, rootMoves, depth, -INF, INF);
            if (!rr.completed || timeOut() || rr.bestMove == null) break;

            bestMove = rr.bestMove;
            bestScore = rr.score;
            for (int i = 0; i < rootMoves.size(); i++) {
                if (sameCoords(rootMoves.get(i), bestMove)) {
                    rootMoves.remove(i);
                    rootMoves.add(0, bestMove);
                    break;
                }
            }
        }
        return new MoveScore(bestMove, bestScore);
    }

    /** 与并行搜索的其它实例共享起始时间 */
    public void setSearchStartMs(long ms) {
        this.searchStartMs = ms;
    }

    public long getSearchStartMs() {
        return searchStartMs;
    }

    /** 输出并记录本次搜索结果 */
    public void finishSearch(Move bestMove, int bestScore) {
        finishSearch(bestMove, bestScore, maxDepth);
    }

    private void finishSearch(Move bestMove, int bestScore, int depth) {
        long elapsed = System.currentTimeMillis() - searchStartMs;
        System.out.println("[AI] d=" + depth + " n=" + nodesSearched
                + " s=" + bestScore + " t=" + elapsed + "ms -> " + bestMove);

        lastBestMove = bestMove;
        lastBestScore = bestScore;
    }

    private boolean timeOut() {
        long elapsed = System.currentTimeMillis() - searchStartMs;
        return elapsed > softTimeLimitMs || elapsed > hardTimeLimitMs;
    }

    // ==================== Zobrist Hash ====================
    long zobristHash(Board board, Color side) {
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

    // ==================== Transposition Table ====================
    private int ttIdx(long hash) { return (int) (hash & ttMask); }

    int ttProbe(long hash, int depth, int alpha, int beta) {
        return ttProbe(hash, depth, alpha, beta, 0);
    }

    int ttProbe(long hash, int depth, int alpha, int beta, int ply) {
        int idx = ttIdx(hash);
        if (ttHash[idx] != hash) return TT_MISS;
        if ((ttDepth[idx] & 0xFF) < depth) return TT_MISS;

        int s = scoreFromTT(ttScore[idx], ply);
        int t = ttType[idx];
        if (t == TT_EXACT) return s;
        if (t == TT_ALPHA && s <= alpha) return s;
        if (t == TT_BETA && s >= beta) return s;
        return TT_MISS;
    }

    void ttRecord(long hash, int depth, int score, int alpha, int beta) {
        ttRecord(hash, depth, score, alpha, beta, 0);
    }

    void ttRecord(long hash, int depth, int score, int alpha, int beta, int ply) {
        int idx = ttIdx(hash);
        int stored = scoreToTT(score, ply);
        int type = score >= beta ? TT_BETA : (score <= alpha ? TT_ALPHA : TT_EXACT);
        int existingDepth = ttHash[idx] == hash ? (ttDepth[idx] & 0xFF) : -1;
        if (existingDepth <= depth) {
            ttHash[idx]  = hash;
            ttScore[idx] = stored;
            ttDepth[idx] = (byte) depth;
            ttType[idx]  = (byte) type;
        }
    }

    /** 将杀分转为相对节点（与 ply 无关）的存储形式 */
    private static int scoreToTT(int score, int ply) {
        if (score > MATE_THRESHOLD) return score - ply * MATE_PLY_STEP;
        if (score < -MATE_THRESHOLD) return score + ply * MATE_PLY_STEP;
        return score;
    }

    /** 还原存储的将杀分到当前 ply */
    private static int scoreFromTT(int stored, int ply) {
        if (stored > MATE_THRESHOLD) return stored + ply * MATE_PLY_STEP;
        if (stored < -MATE_THRESHOLD) return stored - ply * MATE_PLY_STEP;
        return stored;
    }

    // ==================== History ====================
    private int historyGet(Move m) {
        return m.piece.color == Color.RED
                ? historyRed[m.fromRow * 9 + m.fromCol]
                : historyBlack[m.fromRow * 9 + m.fromCol];
    }

    private void historyAdd(Move m, int bonus) {
        int i = m.fromRow * 9 + m.fromCol;
        int[] arr = m.piece.color == Color.RED ? historyRed : historyBlack;
        arr[i] += bonus;
        if (arr[i] > 30000) {
            for (int j = 0; j < arr.length; j++) arr[j] >>= 1;
        }
    }

    // ==================== Alpha-Beta Search ====================
    int alphaBeta(Board board, int depth, int alpha, int beta,
                  Color color, int ply) {
        if (timeOut()) return 0;
        nodesSearched++;

        if (depth <= 0) {
            return quiescence(board, alpha, beta, color, ply);
        }

        long hash = zobristHash(board, color);
        int ttScore = ttProbe(hash, depth, alpha, beta, ply);
        if (ttScore != TT_MISS) return ttScore;

        List<Move> moves = MoveValidator.getAllLegalMoves(board, color);
        if (moves.isEmpty()) {
            // 将死与困毙均判当前走子方负
            int mate = -(MATE_BASE + ply * MATE_PLY_STEP);
            ttRecord(hash, depth, mate, alpha, beta, ply);
            return mate;
        }

        boolean inCheck = MoveValidator.isCheck(board, color);
        sortMoves(moves, color, ply);

        // 被将军时不应用宽度限制（必须搜索全部解将着法）
        int searchLimit = moves.size();
        if (!inCheck && depth >= 4 && moves.size() > 24) {
            searchLimit = 24;
        }

        int origAlpha = alpha;
        int best = Integer.MIN_VALUE + 1;
        boolean timedOut = false;

        for (int i = 0; i < searchLimit; i++) {
            if (timeOut()) {
                timedOut = true;
                break;
            }
            Move move = moves.get(i);

            int score;
            if (i == 0) {
                move.execute(board);
                score = -alphaBeta(board, depth - 1, -beta, -alpha,
                        color.opposite(), ply + 1);
                move.undo(board);
            } else {
                int r = (depth >= 3 && i >= 4) ? 2 : 1;
                move.execute(board);
                score = -alphaBeta(board, depth - 1 - r,
                        -alpha - 1, -alpha, color.opposite(), ply + 1);
                move.undo(board);
                if (score > alpha && score < beta) {
                    move.execute(board);
                    score = -alphaBeta(board, depth - 1,
                            -beta, -alpha, color.opposite(), ply + 1);
                    move.undo(board);
                }
            }

            if (score > best) best = score;
            if (score > alpha) alpha = score;

            if (beta <= alpha) {
                if (move.captured == null) recordKiller(move, ply);
                historyAdd(move, depth * depth);
                break;
            }
        }

        if (!timedOut && !timeOut()) {
            ttRecord(hash, depth, best, origAlpha, beta, ply);
        }
        return best;
    }

    // ==================== Quiescence Search ====================
    int quiescence(Board board, int alpha, int beta, Color color, int ply) {
        if (timeOut()) return 0;
        nodesSearched++;
        if (ply > 24) return evaluateFor(board, color);

        List<Move> legal = MoveValidator.getAllLegalMoves(board, color);
        if (legal.isEmpty()) {
            // 将死与困毙均判当前走子方负
            return -(MATE_BASE + ply * MATE_PLY_STEP);
        }

        boolean inCheck = MoveValidator.isCheck(board, color);
        int standPat = evaluateFor(board, color);

        if (!inCheck) {
            if (standPat >= beta) return beta;
            if (standPat > alpha) alpha = standPat;
        }

        List<Move> moves;
        if (inCheck) {
            // 被将军：不做 stand-pat，搜索全部合法解将着法
            moves = legal;
        } else {
            moves = new ArrayList<>();
            for (Move m : legal) {
                if (board.get(m.toRow, m.toCol) != null) moves.add(m);
            }
            if (moves.isEmpty()) return standPat;
        }

        moves.sort((a, b) -> mvvScore(b) - mvvScore(a));

        int best = inCheck ? Integer.MIN_VALUE + 1 : standPat;
        for (Move move : moves) {
            if (timeOut()) break;
            move.execute(board);
            int score = -quiescence(board, -beta, -alpha, color.opposite(), ply + 1);
            move.undo(board);

            if (score > best) best = score;
            if (score > alpha) alpha = score;
            if (alpha >= beta) break;
        }
        return best;
    }

    protected int evaluateFor(Board board, Color color) {
        int eval = evaluator.evaluate(board);
        return color == Color.RED ? eval : -eval;
    }

    // ==================== Move Ordering ====================
    void recordKiller(Move move, int ply) {
        if (move.captured != null) return;
        if (ply >= 0 && ply < killers.length) {
            if (!move.equals(killers[ply][0])) {
                killers[ply][1] = killers[ply][0];
                killers[ply][0] = move;
            }
        }
    }

    void sortMoves(List<Move> moves, Color color, int ply) {
        Move[] k = ply >= 0 && ply < killers.length ? killers[ply] : null;

        moves.sort((a, b) -> {
            // 1. 吃子优先
            int va = mvvScore(a), vb = mvvScore(b);
            if (vb != va) return vb - va;

            // 2. Killer（按坐标/棋子类型匹配，而非对象引用）
            if (k != null) {
                boolean aK = a.equals(k[0]) || a.equals(k[1]);
                boolean bK = b.equals(k[0]) || b.equals(k[1]);
                if (aK && !bK) return -1;
                if (bK && !aK) return  1;
            }

            // 3. History
            int ha = historyGet(a), hb = historyGet(b);
            if (hb != ha) return hb - ha;

            return 0;
        });
    }

    private int mvvScore(Move m) {
        if (m.captured == null) return 0;
        return evaluator.getBaseValue(m.captured.type) * 100
                - evaluator.getBaseValue(m.piece.type);
    }
}
