package com.chess.engine;

import com.chess.ai.Difficulty;
import com.chess.model.*;
import com.chess.pieces.Cannon;
import com.chess.pieces.Chariot;
import com.chess.pieces.King;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParallelChessAITest {

    @Test
    void childTtSizeConfigurableAndMemoryWithinBudget() {
        ParallelChessAI defaultAi = new ParallelChessAI(Difficulty.HARD);
        assertEquals(ParallelChessAI.DEFAULT_CHILD_TT_SIZE, defaultAi.getChildTtSize());
        assertTrue(defaultAi.getMaxParallelTTMemoryBytes() <= 64L * 1024 * 1024,
                "并行置换表总内存超出 64MB 预算");

        ParallelChessAI smallAi = new ParallelChessAI(Difficulty.HARD, 1 << 14);
        assertEquals(1 << 14, smallAi.getChildTtSize());
        assertTrue(smallAi.getChildTtSize() < defaultAi.getChildTtSize());
        assertTrue(smallAi.getMaxParallelTTMemoryBytes() < defaultAi.getMaxParallelTTMemoryBytes());
    }

    @Test
    void hardParallelReturnsLegalMoveWithinTimeLimit() {
        ParallelChessAI ai = new ParallelChessAI(Difficulty.HARD);
        ai.setSoftTimeLimitMs(200);
        ai.setHardTimeLimitMs(400);

        Board b = new Board();
        b.set(9, 4, new King(Color.RED, 9, 4));
        b.set(0, 3, new King(Color.BLACK, 0, 3));
        b.set(9, 0, new Chariot(Color.RED, 9, 0));
        b.set(9, 8, new Chariot(Color.RED, 9, 8));
        b.set(0, 0, new Chariot(Color.BLACK, 0, 0));
        b.set(0, 8, new Chariot(Color.BLACK, 0, 8));
        b.set(7, 1, new Cannon(Color.RED, 7, 1));
        b.set(2, 7, new Cannon(Color.BLACK, 2, 7));

        long t0 = System.currentTimeMillis();
        Move move = ai.getBestMove(b, Color.RED);
        long elapsed = System.currentTimeMillis() - t0;

        assertNotNull(move);
        final Move chosen = move;
        List<Move> legal = MoveValidator.getAllLegalMoves(b, Color.RED);
        assertTrue(legal.stream().anyMatch(m -> m.equals(chosen)), "并行搜索返回非法着法");
        assertTrue(elapsed < 3000, "并行搜索应在时限内返回，实际 " + elapsed + "ms");
    }
}
