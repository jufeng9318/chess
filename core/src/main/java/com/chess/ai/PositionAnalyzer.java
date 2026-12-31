package com.chess.ai;

import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;

/**
 * 浅层/限时局面分析辅助，供桌面端与 Web 端复用。
 */
public final class PositionAnalyzer {
    private PositionAnalyzer() {
    }

    /**
     * 分析指定局面。
     *
     * @param board       局面（不会被修改）
     * @param side        轮走方
     * @param depth       搜索深度（建议 3–5）
     * @param timeLimitMs 软时限（毫秒）
     * @return 最佳着法与分数（side 视角）
     */
    public static AnalysisResult analyze(Board board, Color side, int depth, long timeLimitMs) {
        ChessAI ai = new ChessAI(depth);
        ai.setSoftTimeLimitMs(timeLimitMs);
        Move best = ai.getBestMove(board.copy(), side);
        int score = ai.getLastBestScore();
        if (score == Integer.MIN_VALUE + 1) {
            int eval = new Evaluator().evaluate(board);
            score = side == Color.RED ? eval : -eval;
        }
        return new AnalysisResult(best, score);
    }
}
