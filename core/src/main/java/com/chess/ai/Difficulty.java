package com.chess.ai;

/**
 * 难度配置唯一来源：最大深度、软/硬时限（桌面与 Web）以及拟人失误概率。
 */
public enum Difficulty {
    EASY(4, 1000, 2000, 500, 1000, 0.30),
    MEDIUM(6, 3000, 5000, 2000, 3000, 0.05),
    HARD(10, 6000, 8000, 6000, 8000, 0.0);

    /** 最大搜索深度 */
    public final int maxDepth;
    /** 兼容旧字段，等同 maxDepth */
    public final int depth;
    /** 桌面端软时限（毫秒）：超过后不再开始新的迭代深度 */
    public final long softTimeLimitMs;
    /** 桌面端硬时限（毫秒）：搜索中兜底中止 */
    public final long hardTimeLimitMs;
    /** Web 端软时限（毫秒） */
    public final long webSoftTimeLimitMs;
    /** Web 端硬时限（毫秒） */
    public final long webHardTimeLimitMs;
    /** 拟人失误概率：按此概率从合法候选着法中随机选择非最优着法 */
    public final double blunderRate;

    Difficulty(int maxDepth, long softTimeLimitMs, long hardTimeLimitMs,
               long webSoftTimeLimitMs, long webHardTimeLimitMs, double blunderRate) {
        this.maxDepth = maxDepth;
        this.depth = maxDepth;
        this.softTimeLimitMs = softTimeLimitMs;
        this.hardTimeLimitMs = hardTimeLimitMs;
        this.webSoftTimeLimitMs = webSoftTimeLimitMs;
        this.webHardTimeLimitMs = webHardTimeLimitMs;
        this.blunderRate = blunderRate;
    }
}
