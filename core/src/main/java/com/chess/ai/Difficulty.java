package com.chess.ai;

/**
 * 难度配置唯一来源：最大深度、软/硬时限与拟人失误策略。
 * ChessAI、桌面端与 Web 端共用同一份配置。
 */
public enum Difficulty {
    EASY(4, 1000, 500, 2000, 0.35, 3),
    MEDIUM(6, 3000, 2000, 5000, 0.05, 2),
    HARD(10, 6000, 6000, 8000, 0.0, 1);

    /** 最大搜索深度 */
    public final int maxDepth;
    /** 兼容旧字段，与 maxDepth 一致 */
    public final int depth;
    /** 桌面端软时限（毫秒） */
    public final long softTimeLimitMs;
    /** Web 端软时限（毫秒） */
    public final long webSoftTimeLimitMs;
    /** 硬时限（毫秒），软时限触发后不再加深 */
    public final long hardTimeLimitMs;
    /** 拟人失误概率（0 表示总选最优着） */
    public final double mistakeRate;
    /** 失误时从评分最高的前 N 个候选中选择 */
    public final int randomTopN;

    Difficulty(int maxDepth, long softTimeLimitMs, long webSoftTimeLimitMs,
               long hardTimeLimitMs, double mistakeRate, int randomTopN) {
        this.maxDepth = maxDepth;
        this.depth = maxDepth;
        this.softTimeLimitMs = softTimeLimitMs;
        this.webSoftTimeLimitMs = webSoftTimeLimitMs;
        this.hardTimeLimitMs = hardTimeLimitMs;
        this.mistakeRate = mistakeRate;
        this.randomTopN = Math.max(1, randomTopN);
    }

    /** 按运行端返回软时限（Web 端使用更短的预算） */
    public long softLimitMs(boolean web) {
        return web ? webSoftTimeLimitMs : softTimeLimitMs;
    }

    public int getMaxDepth() {
        return maxDepth;
    }

    public long getSoftTimeLimitMs() {
        return softTimeLimitMs;
    }

    public long getHardTimeLimitMs() {
        return hardTimeLimitMs;
    }

    public double getMistakeRate() {
        return mistakeRate;
    }

    public int getRandomTopN() {
        return randomTopN;
    }
}
