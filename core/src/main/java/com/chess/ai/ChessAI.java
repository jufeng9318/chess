package com.chess.ai;

import com.chess.model.*;
import java.util.*;

/**
 * 中国象棋 AI — 专家增强版
 *
 * 核心特性：
 * 1. 迭代加深 Alpha-Beta（Negamax）+ PVS + LMR + 置换表 + Killer/History + 静态搜索 + 期望窗口
 * 2. 置换表键值包含轮走方，支持 ALPHA/BETA/EXACT 三种类型，将杀分按 ply 归一化存储
 * 3. Killer 按着法坐标/类型比较（Move.equals），不依赖对象引用
 * 4. 静态搜索只搜索过滤送将后的合法着法；被将军时搜索全部合法解将着法且不做 stand-pat
 * 5. 被将军时不应用宽度截断
 * 6. 难度配置集中由 {@link Difficulty} 提供，EASY 按配置概率走候选/次优着法
 */
public class ChessAI {
    public static final int DEFAULT_TT_SIZE = 1 << 20;
    public static final int MIN_TT_SIZE = 1 << 10;

    private static final int MATE_BASE = 90000;
    private static final int MATE_PLY_STEP = 50;
    private static final int MATE_THRESHOLD = 80000;
    private static final int UNINIT_SCORE = Integer.MIN_VALUE + 1;
    private static final int MAX_QUIESCENCE_PLY = 30;

    private final int maxDepth;
    private final Difficulty difficulty;
    private final Evaluator evaluator;
    private final int ttSize;
    private final boolean blunderEnabled;
    private final double blunderRate;
    private final Random random = new Random();

    private int nodesSearched = 0;
    private long searchStartMs = 0;
    private long softTimeLimitMs;
    private long hardTimeLimitMs;
    private int lastCompletedDepth = 0;

    // 置换表（定长数组，比 HashMap 更快）
    private static final long TT_EMPTY = Long.MAX_VALUE;
    private final long[]  ttHash;
    private final int[]   ttScore;
    private final byte[]  ttDepth;
    private final byte[]  ttType;
    private static final int TT_ALPHA = 0, TT_BETA = 1, TT_EXACT = 2;

    // History Heuristic（每个格子一个分数）
    private final int[] historyRed   = new int[90];
    private final int[] historyBlack = new int[90];

    // Killer moves [ply][2]
    private final Move[][] killers = new Move[64][2];

    // 开局库
    private final OpeningBook openingBook = new OpeningBook();

    private Move lastBestMove = null;
    private int lastBestScore = UNINIT_SCORE;

    public ChessAI(Difficulty difficulty) {
        this(difficulty, DEFAULT_TT_SIZE);
    }

    /** 指定置换表大小（2 的幂，最小 MIN_TT_SIZE），供并行子实例控制内存 */
    public ChessAI(Difficulty difficulty, int ttSize) {
        this(difficulty, difficulty.maxDepth,
                difficulty.softTimeLimitMs, difficulty.hardTimeLimitMs,
                difficulty.blunderRate, ttSize);
    }

    /** 分析/自定义深度用途：指定最大深度，不启用拟人失误，默认 6 秒/8 秒时限 */
    public ChessAI(int depth) {
        this(Difficulty.MEDIUM, Math.max(1, depth),
                Difficulty.HARD.softTimeLimitMs, Difficulty.HARD.hardTimeLimitMs,
                0.0, DEFAULT_TT_SIZE);
    }

    private ChessAI(Difficulty difficulty, int maxDepth,
                    long softTimeLimitMs, long hardTimeLimitMs,
                    double blunderRate, int ttSize) {
        this.difficulty = difficulty;
        this.maxDepth = maxDepth;
        this.softTimeLimitMs = softTimeLimitMs;
        this.hardTimeLimitMs = hardTimeLimitMs;
        this.blunderEnabled = blunderRate > 0;
        this.blunderRate = blunderRate;
        int size = MIN_TT_SIZE;
        while (size < ttSize && size < (1 << 30)) size <<= 1;
        this.ttSize = size;
        this.ttHash  = new long[size];
        this.ttScore = new int[size];
        this.ttDepth = new byte[size];
        this.ttType  = new byte[size];
        this.evaluator = new Evaluator();
        Arrays.fill(ttHash, TT_EMPTY);
    }

    /** 设置单次搜索软时限（毫秒），并同步收紧硬时限；用于分析等场景 */
    public void setSoftTimeLimitMs(long ms) {
        long s = Math.max(50, ms);
        this.softTimeLimitMs = s;
        this.hardTimeLimitMs = Math.max(s, Math.min(this.hardTimeLimitMs, s * 2));
    }

    /** 设置硬时限（毫秒） */
    public void setHardTimeLimitMs(long ms) {
        long h = Math.max(50, ms);
        this.hardTimeLimitMs = h;
        if (this.softTimeLimitMs > h) this.softTimeLimitMs = h;
    }

    public long getSoftTimeLimitMs() { return softTimeLimitMs; }
    public long getHardTimeLimitMs() { return hardTimeLimitMs; }

    public void setRandomSeed(long seed) {
        random.setSeed(seed);
    }

    public int getLastBestScore() {
        return lastBestScore;
    }

    public int getTTSize() { return ttSize; }

    public long getTTMemoryBytes() {
        return (long) ttSize * (8L + 4L + 1L + 1L);
    }

    /** 单线程搜索最佳着法（Web 端直接使用；桌面端并行版本见 ParallelChessAI） */
    public Move getBestMove(Board board, Color color) {
        beginSearch();

        // 优先查询开局库
        Move bookMove = findBookMove(board, color);
        if (bookMove != null) {
            System.out.println("[AI] Book move: " + bookMove);
            int eval = evaluator.evaluate(board);
            lastBestMove = bookMove;
            lastBestScore = color == Color.RED ? eval : -eval;
            return bookMove;
        }

        List<Move> rootMoves = orderedRootMoves(board, color);
        if (rootMoves.isEmpty()) return null;

        Move best = getBestMoveSingle(board, color, rootMoves);
        if (best != null && blunderEnabled && rootMoves.size() > 1
                && random.nextDouble() < blunderRate) {
            Move blunder = chooseBlunderMove(rootMoves, best);
            if (blunder != null) {
                System.out.println("[AI] Blunder: " + blunder + " (best " + best + ")");
                lastBestMove = blunder;
                return blunder;
            }
        }
        return best;
    }

    private Move chooseBlunderMove(List<Move> rootMoves, Move best) {
        List<Move> candidates = new ArrayList<>();
        for (Move m : rootMoves) {
            if (!m.equals(best)) candidates.add(m);
        }
        if (candidates.isEmpty()) return null;
        return candidates.get(random.nextInt(candidates.size()));
    }

    /** 初始化一次搜索的计时与启发式数据；并行搜索时由外层统一调用 */
    public void beginSearch() {
        nodesSearched = 0;
        searchStartMs = System.currentTimeMillis();
        lastCompletedDepth = 0;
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

        // 根节点缓存：将上一层的最佳着法移到最前面优先搜索
        if (lastBestMove != null) {
            for (int i = 0; i < rootMoves.size(); i++) {
                Move m = rootMoves.get(i);
                if (m.equals(lastBestMove)) {
                    rootMoves.remove(i);
                    rootMoves.add(0, m);
                    break;
                }
            }
        }
        return rootMoves;
    }

    /** 单线程搜索（给定已排序根着法） */
    private Move getBestMoveSingle(Board board, Color color, List<Move> rootMoves) {
        Move bestMove = rootMoves.get(0);
        int bestScore = UNINIT_SCORE;
        int completedDepth = 0;

        for (int depth = 3; depth <= maxDepth; depth++) {
            if (softTimeOut()) break;

            sortMoves(rootMoves, color, 0);

            int window = depth >= 4 ? 30 : 50;
            int alpha = bestScore == UNINIT_SCORE
                    ? UNINIT_SCORE : Math.max(UNINIT_SCORE, bestScore - window);
            int beta  = bestScore == UNINIT_SCORE
                    ? Integer.MAX_VALUE - 1 : Math.min(Integer.MAX_VALUE - 1, bestScore + window);

            int localBest;
            Move localBestMove;
            boolean aborted;

            while (true) {
                localBest = UNINIT_SCORE;
                localBestMove = bestMove;
                aborted = false;
                int searchAlpha = alpha;

                for (Move move : rootMoves) {
                    if (timeOut()) {
                        aborted = true;
                        break;
                    }

                    move.execute(board);
                    int score = -alphaBeta(board, depth - 1, -beta, -searchAlpha,
                            color.opposite(), 1);
                    move.undo(board);

                    if (score > localBest) {
                        localBest = score;
                        localBestMove = move;
                    }
                    if (score > searchAlpha) searchAlpha = score;
                    if (searchAlpha >= beta) break;
                }

                if (aborted) break;

                // Aspiration 失败时扩大到全窗口重搜
                if (localBest <= alpha || localBest >= beta) {
                    alpha = UNINIT_SCORE;
                    beta = Integer.MAX_VALUE - 1;
                    continue;
                }
                break;
            }

            if (!aborted && localBest > UNINIT_SCORE) {
                bestScore = localBest;
                bestMove  = localBestMove;
                completedDepth = depth;
            }
        }

        finishSearch(bestMove, bestScore, completedDepth);
        return bestMove;
    }

    /** 搜索结果（着法 + 分数 + 节点/深度统计），供外部并行搜索合并结果使用 */
    public static final class MoveScore {
        public final Move move;
        public final int score;
        public final int nodes;
        public final int depth;
        public MoveScore(Move move, int score) {
            this(move, score, 0, 0);
        }
        public MoveScore(Move move, int score, int nodes, int depth) {
            this.move = move;
            this.score = score;
            this.nodes = nodes;
            this.depth = depth;
        }
    }

    /**
     * 在给定根着法子集上做单线程迭代加深搜索。
     * 供桌面端并行搜索把根着法分组后调用。
     */
    public MoveScore searchRootSubset(Board board, Color color, List<Move> rootMoves) {
        if (rootMoves.isEmpty()) return new MoveScore(null, UNINIT_SCORE, 0, 0);
        Move localBestMove = rootMoves.get(0);
        int localBestScore = UNINIT_SCORE;
        int completedDepth = 0;

        for (int depth = 3; depth <= maxDepth; depth++) {
            if (softTimeOut()) break;
            sortMoves(rootMoves, color, 0);

            int localBest = UNINIT_SCORE;
            Move localBestMoveAtDepth = localBestMove;
            boolean aborted = false;
            int alpha = UNINIT_SCORE;
            int beta = Integer.MAX_VALUE - 1;

            for (Move move : rootMoves) {
                if (timeOut()) {
                    aborted = true;
                    break;
                }
                move.execute(board);
                int score = -alphaBeta(board, depth - 1, -beta, -alpha, color.opposite(), 1);
                move.undo(board);

                if (score > localBest) {
                    localBest = score;
                    localBestMoveAtDepth = move;
                }
                if (score > alpha) alpha = score;
            }

            if (!aborted && localBest > UNINIT_SCORE) {
                localBestScore = localBest;
                localBestMove = localBestMoveAtDepth;
                completedDepth = depth;
            }
        }
        return new MoveScore(localBestMove, localBestScore, nodesSearched, completedDepth);
    }

    public int getNodesSearched() { return nodesSearched; }

    protected void setLastCompletedDepth(int depth) { this.lastCompletedDepth = depth; }

    protected void setNodesSearched(int nodes) { this.nodesSearched = nodes; }

    /** 与并行搜索的其它实例共享起始时间 */
    public void setSearchStartMs(long ms) {
        this.searchStartMs = ms;
    }

    public long getSearchStartMs() {
        return searchStartMs;
    }

    /** 输出并记录本次搜索结果 */
    public void finishSearch(Move bestMove, int bestScore) {
        finishSearch(bestMove, bestScore, lastCompletedDepth);
    }

    private void finishSearch(Move bestMove, int bestScore, int completedDepth) {
        long elapsed = System.currentTimeMillis() - searchStartMs;
        int shownDepth = completedDepth > 0 ? completedDepth : maxDepth;
        System.out.println("[AI] d=" + shownDepth + " n=" + nodesSearched
                + " s=" + bestScore + " t=" + elapsed + "ms -> " + bestMove);

        lastBestMove = bestMove;
        lastBestScore = bestScore;
        lastCompletedDepth = completedDepth;
    }

    public Difficulty getDifficulty() { return difficulty; }
    public int getMaxDepth()          { return maxDepth; }

    private long elapsedMs() {
        return System.currentTimeMillis() - searchStartMs;
    }

    /** 软时限：不再开始新的迭代深度 */
    private boolean softTimeOut() {
        return elapsedMs() >= softTimeLimitMs;
    }

    /** 硬时限：搜索中兜底中止 */
    private boolean timeOut() {
        return elapsedMs() >= hardTimeLimitMs;
    }

    // ==================== Transposition Table ====================
    private int ttIdx(long hash) { return (int) (hash & (ttSize - 1)); }

    static int scoreToTT(int score, int ply) {
        if (score > MATE_THRESHOLD) return score - ply * MATE_PLY_STEP;
        if (score < -MATE_THRESHOLD) return score + ply * MATE_PLY_STEP;
        return score;
    }

    static int scoreFromTT(int score, int ply) {
        if (score > MATE_THRESHOLD) return score + ply * MATE_PLY_STEP;
        if (score < -MATE_THRESHOLD) return score - ply * MATE_PLY_STEP;
        return score;
    }

    private int ttProbe(long hash, int depth, int alpha, int beta, int ply) {
        int idx = ttIdx(hash);
        if (ttHash[idx] != hash) return UNINIT_SCORE;
        if (ttDepth[idx] < depth) return UNINIT_SCORE;

        int s = scoreFromTT(ttScore[idx], ply);
        int t = ttType[idx];
        if (t == TT_EXACT) return s;
        if (t == TT_ALPHA && s <= alpha) return s;
        if (t == TT_BETA  && s >= beta)  return s;
        return UNINIT_SCORE;
    }

    private void ttRecord(long hash, int depth, int score, int alpha, int beta, int ply) {
        int idx = ttIdx(hash);
        int type = score >= beta ? TT_BETA : (score <= alpha ? TT_ALPHA : TT_EXACT);
        if (ttDepth[idx] <= depth || ttHash[idx] != hash) {
            ttHash[idx]  = hash;
            ttScore[idx] = scoreToTT(score, ply);
            ttDepth[idx] = (byte) depth;
            ttType[idx]  = (byte) type;
        }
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
            List<Move> legal = MoveValidator.getAllLegalMoves(board, color);
            if (legal.isEmpty()) {
                return -(MATE_BASE + ply * MATE_PLY_STEP);
            }
            return quiescence(board, alpha, beta, color, ply, legal);
        }

        List<Move> moves = MoveValidator.getAllLegalMoves(board, color);
        if (moves.isEmpty()) {
            // 将死与困毙均判当前走子方负
            return -(MATE_BASE + ply * MATE_PLY_STEP);
        }

        long hash = Zobrist.hash(board, color);
        int ttScore = ttProbe(hash, depth, alpha, beta, ply);
        if (ttScore != UNINIT_SCORE) return ttScore;

        boolean inCheck = MoveValidator.isCheck(board, color);
        sortMoves(moves, color, ply);

        // 深度较深且未被将军时限制宽度；被将军时必须搜索全部合法解将着法
        int searchLimit = moves.size();
        if (!inCheck && depth >= 4 && moves.size() > 24) {
            searchLimit = 24;
        }

        int best = UNINIT_SCORE;

        for (int i = 0; i < searchLimit; i++) {
            if (timeOut()) break;
            Move move = moves.get(i);

            int score;
            if (i == 0) {
                move.execute(board);
                score = -alphaBeta(board, depth - 1, -beta, -alpha,
                        color.opposite(), ply + 1);
                move.undo(board);
            } else {
                // LMR（延迟缩减）：浅一层搜索
                int r = (depth >= 3 && i >= 4) ? 2 : 1;
                move.execute(board);
                score = -alphaBeta(board, depth - 1 - r,
                        -alpha - 1, -alpha, color.opposite(), ply + 1);
                move.undo(board);
                // 好于 alpha 则全窗口验证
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

        if (timeOut()) return 0;
        ttRecord(hash, depth, best, alpha, beta, ply);
        return best;
    }

    // ==================== Quiescence Search ====================
    private int evalFor(Board board, Color color) {
        int e = evaluator.evaluate(board);
        return color == Color.RED ? e : -e;
    }

    int quiescence(Board board, int alpha, int beta, Color color, int ply) {
        if (timeOut()) return 0;
        nodesSearched++;
        if (ply > MAX_QUIESCENCE_PLY) return evalFor(board, color);

        if (MoveValidator.isCheck(board, color)) {
            List<Move> evasions = MoveValidator.getAllLegalMoves(board, color);
            if (evasions.isEmpty()) {
                return -(MATE_BASE + ply * MATE_PLY_STEP);
            }
            return searchQuiescenceMoves(board, evasions, alpha, beta, color, ply, UNINIT_SCORE);
        }

        int standPat = evalFor(board, color);
        if (standPat >= beta) return standPat;
        if (standPat > alpha) alpha = standPat;

        List<Move> pseudoCaps = new ArrayList<>();
        for (Piece p : board.getAllPieces(color)) {
            for (Move m : MoveValidator.getLegalMoves(board, p)) {
                Piece target = board.get(m.toRow, m.toCol);
                if (target != null) {
                    m.captured = target;
                    pseudoCaps.add(m);
                }
            }
        }
        if (pseudoCaps.isEmpty()) return standPat;

        List<Move> legalCaps = MoveValidator.filterMovesCausingOwnCheck(board, pseudoCaps);
        if (legalCaps.isEmpty()) return standPat;

        return searchQuiescenceMoves(board, legalCaps, alpha, beta, color, ply, standPat);
    }

    /**
     * 已持有全部合法着法时的静态搜索入口（depth<=0 的叶节点复用 alphaBeta 生成的合法着法）。
     */
    private int quiescence(Board board, int alpha, int beta, Color color, int ply,
                           List<Move> legalMoves) {
        if (timeOut()) return 0;
        nodesSearched++;
        if (legalMoves.isEmpty()) {
            return -(MATE_BASE + ply * MATE_PLY_STEP);
        }
        if (ply > MAX_QUIESCENCE_PLY) return evalFor(board, color);

        if (MoveValidator.isCheck(board, color)) {
            return searchQuiescenceMoves(board, legalMoves, alpha, beta, color, ply, UNINIT_SCORE);
        }

        int standPat = evalFor(board, color);
        if (standPat >= beta) return standPat;
        if (standPat > alpha) alpha = standPat;

        List<Move> legalCaps = new ArrayList<>();
        for (Move m : legalMoves) {
            if (board.get(m.toRow, m.toCol) != null) legalCaps.add(m);
        }
        if (legalCaps.isEmpty()) return standPat;

        return searchQuiescenceMoves(board, legalCaps, alpha, beta, color, ply, standPat);
    }

    private int searchQuiescenceMoves(Board board, List<Move> moves,
                                      int alpha, int beta, Color color, int ply, int best) {
        sortMoves(moves, color, ply);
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

    // ==================== Move Ordering ====================
    void recordKiller(Move move, int ply) {
        if (move.captured != null) return;
        if (ply < killers.length) {
            if (!move.equals(killers[ply][0])) {
                killers[ply][1] = killers[ply][0];
                killers[ply][0] = move;
            }
        }
    }

    void sortMoves(List<Move> moves, Color color, int ply) {
        Move[] k = ply < killers.length ? killers[ply] : null;

        moves.sort((a, b) -> {
            // 1. 吃子优先
            int va = mvvScore(a), vb = mvvScore(b);
            if (vb != va) return vb - va;

            // 2. Killer（按着法坐标/类型匹配）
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
