package com.chess.engine;

import com.chess.ai.ChessEngine;
import com.chess.ai.Difficulty;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;

/**
 * 桌面端自有引擎包装：使用 {@link ParallelChessAI}（HARD 下多线程并行搜索）。
 */
public class ParallelOurEngine implements ChessEngine {
    private final ParallelChessAI ai;

    public ParallelOurEngine(Difficulty difficulty) {
        this.ai = new ParallelChessAI(difficulty);
    }

    @Override
    public Move getBestMove(Board board, Color color) {
        return ai.getBestMove(board, color);
    }

    @Override
    public void shutdown() {
        // 自有 AI 无需额外清理
    }
}
