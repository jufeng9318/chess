package com.chess.game;

/**
 * 单步分析结果（桌面端与 Web 端共用）。
 */
public class PlyAnalysis {
    public final int ply;          // 1-based 步数
    public final int bestScore;    // 走子方视角最佳分数
    public final int actualScore;  // 走子方视角实际着法分数
    public final int redScore;     // 红方视角实际着法分数（用于评估条）
    public final int loss;         // 与最佳着法的分差
    public final String classification; // OK / MISTAKE / BLUNDER
    public final String bestNotation;

    public PlyAnalysis(int ply, int bestScore, int actualScore, int redScore,
                       int loss, String classification, String bestNotation) {
        this.ply = ply;
        this.bestScore = bestScore;
        this.actualScore = actualScore;
        this.redScore = redScore;
        this.loss = loss;
        this.classification = classification;
        this.bestNotation = bestNotation;
    }
}
