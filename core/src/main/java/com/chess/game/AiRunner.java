package com.chess.game;

import com.chess.ai.Difficulty;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;

/**
 * AI 调度接口，用于把搜索放到 UI 线程之外执行。
 * 桌面端用后台线程 + Platform.runLater 实现；Web 端用 Web Worker 实现。
 */
public interface AiRunner {
    interface MoveCallback {
        void onMove(Move move);
    }

    /**
     * 异步计算最佳着法。
     * 回调必须回到与调用者相同的线程（桌面端为 JavaFX 线程，Web 端为主线程）。
     */
    void requestMove(Board boardCopy, Color color, Difficulty difficulty, MoveCallback callback);

    /** 取消未完成的搜索并释放引擎资源 */
    void cancel();
}
