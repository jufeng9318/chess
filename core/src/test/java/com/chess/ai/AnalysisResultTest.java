package com.chess.ai;

import com.chess.model.Board;
import com.chess.model.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisResultTest {

    @Test
    void classificationThresholds() {
        assertEquals("OK", AnalysisResult.classify(0));
        assertEquals("OK", AnalysisResult.classify(150));
        assertEquals("MISTAKE", AnalysisResult.classify(151));
        assertEquals("MISTAKE", AnalysisResult.classify(300));
        assertEquals("BLUNDER", AnalysisResult.classify(301));
        assertEquals("BLUNDER", AnalysisResult.classify(900));
    }

    @Test
    void analyzeReturnsMoveAndScore() {
        Board board = new Board();
        board.init();
        AnalysisResult result = PositionAnalyzer.analyze(board, Color.RED, 2, 300);
        assertNotNull(result.bestMove);
        assertEquals(Color.RED, result.bestMove.piece.color);
        // 初始局面分析应给出合理分数范围
        assertTrue(Math.abs(result.score) < 2000);
    }
}
