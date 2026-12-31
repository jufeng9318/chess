package com.chess.ai;

import com.chess.game.ChineseNotation;
import com.chess.game.GameRecord;
import com.chess.game.MoveRecord;
import com.chess.game.PlyAnalysis;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.MoveValidator;

/**
 * 棋谱单步分析（纯 core 实现，供 Web Worker 与桌面端复用）。
 */
public final class RecordAnalysis {
    public static final int DEFAULT_DEPTH = 3;
    public static final long DEFAULT_TIME_MS = 250;

    private RecordAnalysis() {
    }

    /** 分析第 plyIndex 步（0-based） */
    public static PlyAnalysis analyzePly(GameRecord record, int plyIndex) {
        return analyzePly(record, plyIndex, DEFAULT_DEPTH, DEFAULT_TIME_MS);
    }

    public static PlyAnalysis analyzePly(GameRecord record, int plyIndex, int depth, long timeLimitMs) {
        Board before = record.boardAtPly(plyIndex);
        Color side = record.sideAtPly(plyIndex);
        AnalysisResult best = PositionAnalyzer.analyze(before, side, depth, timeLimitMs);

        MoveRecord mr = record.moves.get(plyIndex);
        Move actual = findLegal(before, side, mr);
        int actualScore = best.score;
        if (actual != null) {
            actual.execute(before);
            AnalysisResult after = PositionAnalyzer.analyze(before, side.opposite(), depth, timeLimitMs);
            actualScore = -after.score;
            actual.undo(before);
        }

        int loss = Math.max(0, best.score - actualScore);
        String cls = AnalysisResult.classify(loss);
        int redScore = side == Color.RED ? actualScore : -actualScore;
        String bestNotation = best.bestMove != null
                ? ChineseNotation.describe(record.boardAtPly(plyIndex), best.bestMove)
                : "";
        return new PlyAnalysis(plyIndex + 1, best.score, actualScore, redScore, loss, cls, bestNotation);
    }

    private static Move findLegal(Board board, Color side, MoveRecord mr) {
        for (Move m : MoveValidator.getAllLegalMoves(board, side)) {
            if (m.fromRow == mr.fromRow && m.fromCol == mr.fromCol
                    && m.toRow == mr.toRow && m.toCol == mr.toCol) {
                return m;
            }
        }
        return null;
    }
}
