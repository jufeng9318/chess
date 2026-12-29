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
    private static final int THREAD_COUNT =
            Math.max(1, Runtime.getRuntime().availableProcessors() - 1);

    public ParallelChessAI(Difficulty difficulty) {
        super(difficulty);
    }

    @Override
    public Move getBestMove(Board board, Color color) {
        // 低难度或单核时直接用 core 的单线程搜索
        if (THREAD_COUNT <= 1 || getMaxDepth() < 8) {
            return super.getBestMove(board, color);
        }

        beginSearch();

        Move bookMove = findBookMove(board, color);
        if (bookMove != null) {
            System.out.println("[AI] Book move: " + bookMove);
            return bookMove;
        }

        List<Move> rootMoves = orderedRootMoves(board, color);
        if (rootMoves.isEmpty()) return null;

        int threads = Math.min(THREAD_COUNT, 4);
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
                ChessAI ai = new ChessAI(getDifficulty());
                ai.setSearchStartMs(startMs);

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
                return new MoveScore(resultMove, local.score);
            }));
        }

        // 收集结果
        Move bestMove = rootMoves.get(0);
        int bestScore = Integer.MIN_VALUE + 1;
        for (Future<MoveScore> future : futures) {
            try {
                MoveScore ms = future.get();
                if (ms.move != null && ms.score > bestScore) {
                    bestScore = ms.score;
                    bestMove = ms.move;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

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
