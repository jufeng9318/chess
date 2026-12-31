package com.chess.engine;

import com.chess.ai.ChessAI;
import com.chess.ai.Difficulty;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.Piece;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 桌面端并行根搜索：把根着法分组交给多线程搜索，结果合并后返回。
 * core 的 {@link ChessAI} 只保留单线程搜索，供 Web 端（TeaVM）直接使用。
 */
public class ParallelChessAI extends ChessAI {
    /** 并行总置换表内存预算（父实例 + 所有子实例） */
    public static final int TT_MEMORY_BUDGET_BYTES = 64 * 1024 * 1024;
    public static final int DEFAULT_MAX_THREADS = 4;
    public static final int DEFAULT_CHILD_TT_SIZE = 1 << 18;
    private static final int MIN_CHILD_TT_SIZE = 1 << 12;
    private static final int MAX_CHILD_TT_SIZE = 1 << 21;

    private static final int AVAILABLE_THREADS =
            Math.max(1, Runtime.getRuntime().availableProcessors());

    private final int maxThreads;
    private final int childTtSize;

    public ParallelChessAI(Difficulty difficulty) {
        this(difficulty, DEFAULT_MAX_THREADS, DEFAULT_CHILD_TT_SIZE);
    }

    /**
     * @param maxThreads   并行线程上限（实际线程数还受可用核心、根着法数与内存预算限制）
     * @param childTtSize  子实例置换表项数（2 的幂）
     */
    public ParallelChessAI(Difficulty difficulty, int maxThreads, int childTtSize) {
        super(difficulty);
        this.maxThreads = Math.max(1, maxThreads);
        this.childTtSize = normalizeChildTtSize(childTtSize);
    }

    private static int normalizeChildTtSize(int size) {
        int s = Math.max(MIN_CHILD_TT_SIZE, Math.min(size, MAX_CHILD_TT_SIZE));
        if ((s & (s - 1)) == 0) return s;
        int p = Integer.highestOneBit(s);
        return p >= MAX_CHILD_TT_SIZE ? MAX_CHILD_TT_SIZE : Math.min(p * 2, MAX_CHILD_TT_SIZE);
    }

    public int getMaxThreads() {
        return maxThreads;
    }

    public int getChildTtSize() {
        return childTtSize;
    }

    /** 计划使用的总置换表内存（字节）：父实例 + threads 个子实例 */
    public int getPlannedTotalTtBytes(int threads) {
        return getTtBytes() + Math.max(0, threads) * childTtSize * TT_ENTRY_BYTES;
    }

    @Override
    public Move getBestMove(Board board, Color color) {
        // 低难度或单核时直接用 core 的单线程搜索
        if (AVAILABLE_THREADS <= 1 || maxThreads <= 1 || getMaxDepth() < 8) {
            return super.getBestMove(board, color);
        }

        beginSearch();

        Move bookMove = findBookMove(board, color);
        if (bookMove != null) {
            System.out.println("[AI] Book move: " + bookMove);
            finishSearch(bookMove, evaluateFor(board, color));
            return bookMove;
        }

        List<Move> rootMoves = orderedRootMoves(board, color);
        if (rootMoves.isEmpty()) return null;

        int desiredThreads = Math.max(2, AVAILABLE_THREADS - 1);
        int threads = Math.min(Math.min(maxThreads, desiredThreads), rootMoves.size());
        // 按内存预算限制并行子实例数量
        int remainingBytes = TT_MEMORY_BUDGET_BYTES - getTtBytes();
        int childBytes = childTtSize * TT_ENTRY_BYTES;
        int budgetThreads = childBytes > 0 ? remainingBytes / childBytes : 0;
        threads = Math.min(threads, budgetThreads);

        if (threads < 2) {
            return super.getBestMove(board, color);
        }

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        List<Future<MoveScore>> futures = new ArrayList<>();
        long startMs = getSearchStartMs();

        int groupSize = Math.max(1, (rootMoves.size() + threads - 1) / threads);
        for (int i = 0; i < threads; i++) {
            final int start = i * groupSize;
            final int end = Math.min(start + groupSize, rootMoves.size());
            if (start >= end) break;

            futures.add(executor.submit(() -> {
                Board b = board.copy();
                ChessAI ai = new ChessAI(getDifficulty(), false, childTtSize);
                ai.setSearchStartMs(startMs);
                ai.setSoftTimeLimitMs(getSoftTimeLimitMs());

                // 创建本地 Move 列表，引用新 board 上的棋子，避免多线程竞争
                List<Move> localMoves = new ArrayList<>();
                for (int j = start; j < end && j < rootMoves.size(); j++) {
                    Move m = rootMoves.get(j);
                    Piece p = b.get(m.fromRow, m.fromCol);
                    if (p != null && p.type == m.piece.type && p.color == m.piece.color) {
                        localMoves.add(new Move(p, m.toRow, m.toCol));
                    }
                }

                MoveScore local = ai.searchRootSubset(b, color, localMoves);

                // 映射回原始 Move
                Move resultMove = null;
                if (local.move != null) {
                    for (int j = start; j < end && j < rootMoves.size(); j++) {
                        Move m = rootMoves.get(j);
                        if (m.fromRow == local.move.fromRow && m.fromCol == local.move.fromCol
                                && m.toRow == local.move.toRow && m.toCol == local.move.toCol) {
                            resultMove = m;
                            break;
                        }
                    }
                }
                return new MoveScore(resultMove, local.score, ai.getNodesSearched());
            }));
        }

        // 收集结果
        Move bestMove = rootMoves.get(0);
        int bestScore = Integer.MIN_VALUE + 1;
        int totalNodes = 0;
        for (Future<MoveScore> future : futures) {
            try {
                MoveScore ms = future.get();
                totalNodes += ms.nodes;
                if (ms.move != null && ms.score > bestScore) {
                    bestScore = ms.score;
                    bestMove = ms.move;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        addNodesSearched(totalNodes);

        executor.shutdown();
        try {
            if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
        }

        finishSearch(bestMove, bestScore);
        return bestMove;
    }
}
