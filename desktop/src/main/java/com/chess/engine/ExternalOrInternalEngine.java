package com.chess.engine;

import com.chess.ai.ChessEngine;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;

/**
 * 外部引擎优先、失败时自动回退到内置引擎的包装器。
 */
public class ExternalOrInternalEngine implements ChessEngine {
    private final ChessEngine external;
    private final ChessEngine internal;

    public ExternalOrInternalEngine(ChessEngine external, ChessEngine internal) {
        this.external = external;
        this.internal = internal;
    }

    @Override
    public Move getBestMove(Board board, Color color) {
        if (external != null) {
            try {
                Move m = external.getBestMove(board.copy(), color);
                if (m != null) return m;
            } catch (Exception e) {
                System.err.println("[Engine] 外部引擎失败，回退内置引擎: " + e.getMessage());
            }
        }
        return internal != null ? internal.getBestMove(board, color) : null;
    }

    @Override
    public void shutdown() {
        if (external != null) external.shutdown();
        if (internal != null) internal.shutdown();
    }
}
