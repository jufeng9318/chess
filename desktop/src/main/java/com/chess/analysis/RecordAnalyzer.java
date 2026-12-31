package com.chess.analysis;

import com.chess.ai.AnalysisResult;
import com.chess.ai.ChessEngine;
import com.chess.ai.Evaluator;
import com.chess.ai.PositionAnalyzer;
import com.chess.engine.ElephantEyeEngine;
import com.chess.game.ChineseNotation;
import com.chess.game.GameRecord;
import com.chess.game.MoveRecord;
import com.chess.game.PlyAnalysis;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.MoveValidator;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * 棋谱逐步分析：计算每步最佳着法与分差，标记失误/严重失误。
 */
public final class RecordAnalyzer {
    public static final int ANALYSIS_DEPTH = 3;
    public static final long ANALYSIS_TIME_MS = 250;

    public interface ProgressListener {
        void onPly(PlyAnalysis analysis, int done, int total);
    }

    private RecordAnalyzer() {
    }

    public static List<PlyAnalysis> analyzeAll(GameRecord record, ChessEngine external,
                                               ProgressListener listener, BooleanSupplier cancelled) {
        List<PlyAnalysis> results = new ArrayList<>();
        int total = record.moves.size();
        for (int i = 0; i < total; i++) {
            if (cancelled != null && cancelled.getAsBoolean()) break;

            Board before = record.boardAtPly(i);
            Color side = record.sideAtPly(i);
            AnalysisResult best = analyze(before, side, external);

            MoveRecord mr = record.moves.get(i);
            Move actual = findLegal(before, side, mr);
            int actualScore = best.score;
            if (actual != null) {
                actual.execute(before);
                AnalysisResult after = analyze(before, side.opposite(), external);
                actualScore = -after.score;
                actual.undo(before);
            }
            int loss = Math.max(0, best.score - actualScore);
            String cls = AnalysisResult.classify(loss);
            int redScore = side == Color.RED ? actualScore : -actualScore;
            String bestNotation = "";
            if (best.bestMove != null) {
                Board beforeCopy = record.boardAtPly(i);
                bestNotation = ChineseNotation.describe(beforeCopy, best.bestMove);
            }
            PlyAnalysis pa = new PlyAnalysis(i + 1, best.score, actualScore, redScore, loss, cls, bestNotation);
            results.add(pa);
            if (listener != null) listener.onPly(pa, i + 1, total);
        }
        return results;
    }

    public static AnalysisResult analyze(Board board, Color side, ChessEngine external) {
        if (external != null) {
            try {
                Move m = external.getBestMove(board.copy(), side);
                if (m != null) {
                    int score;
                    if (external instanceof ElephantEyeEngine e) {
                        score = e.getLastScore();
                    } else {
                        int eval = new Evaluator().evaluate(board);
                        score = side == Color.RED ? eval : -eval;
                    }
                    return new AnalysisResult(m, score);
                }
            } catch (Exception ignored) {
            }
        }
        return PositionAnalyzer.analyze(board, side, ANALYSIS_DEPTH, ANALYSIS_TIME_MS);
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
