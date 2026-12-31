package com.chess.controller;

import com.chess.ai.ChessEngine;
import com.chess.ai.Difficulty;
import com.chess.engine.ElephantEyeEngine;
import com.chess.engine.EngineSettings;
import com.chess.engine.ExternalOrInternalEngine;
import com.chess.engine.ParallelOurEngine;
import com.chess.game.AiRunner;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import javafx.application.Platform;

/**
 * 桌面端 AI 调度：后台线程搜索，结果通过 Platform.runLater 回到 JavaFX 线程。
 * 启用外部引擎且难度为 HARD 时优先使用外部引擎，不可用时自动回退内置引擎。
 */
public class FxAiRunner implements AiRunner {
    private ChessEngine engine;
    private Difficulty engineDifficulty;
    private Thread worker;

    @Override
    public void requestMove(Board boardCopy, Color color, Difficulty difficulty, MoveCallback callback) {
        if (engine == null || engineDifficulty != difficulty) {
            if (engine != null) engine.shutdown();
            engine = createEngine(difficulty);
            engineDifficulty = difficulty;
        }
        final ChessEngine currentEngine = engine;

        Thread t = new Thread(() -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                return;
            }
            Move result = currentEngine.getBestMove(boardCopy, color);
            Platform.runLater(() -> callback.onMove(result));
        }, "ai-worker");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    private ChessEngine createEngine(Difficulty difficulty) {
        ChessEngine internal = new ParallelOurEngine(difficulty);
        if (difficulty == Difficulty.HARD
                && EngineSettings.isExternalEnabled()
                && !EngineSettings.getEnginePath().isEmpty()) {
            ChessEngine external = new ElephantEyeEngine(
                    EngineSettings.getEnginePath(), EngineSettings.getEngineDepth());
            return new ExternalOrInternalEngine(external, internal);
        }
        return internal;
    }

    @Override
    public void cancel() {
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        if (engine != null) {
            engine.shutdown();
            engine = null;
            engineDifficulty = null;
        }
    }
}
