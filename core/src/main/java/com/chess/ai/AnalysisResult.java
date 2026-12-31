package com.chess.ai;

import com.chess.model.Move;

/**
 * 局面分析结果：最佳着法与分数（均为当前走子方视角，正数占优）。
 */
public class AnalysisResult {
    public static final int MISTAKE_THRESHOLD = 150;
    public static final int BLUNDER_THRESHOLD = 300;

    public final Move bestMove;
    public final int score;

    public AnalysisResult(Move bestMove, int score) {
        this.bestMove = bestMove;
        this.score = score;
    }

    /**
     * 根据实际着法与最佳着法的分差分类：
     * 分差 > 300 为严重失误（BLUNDER），> 150 为失误（MISTAKE），否则 OK。
     */
    public static String classify(int loss) {
        if (loss > BLUNDER_THRESHOLD) return "BLUNDER";
        if (loss > MISTAKE_THRESHOLD) return "MISTAKE";
        return "OK";
    }
}
