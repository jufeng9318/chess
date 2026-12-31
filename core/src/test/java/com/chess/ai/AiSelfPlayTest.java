package com.chess.ai;

import com.chess.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiSelfPlayTest {

    @Test
    void selfPlayEachDifficultyProducesOnlyLegalMoves() {
        for (Difficulty d : Difficulty.values()) {
            for (int game = 0; game < 2; game++) {
                playGame(d, game);
            }
        }
    }

    private void playGame(Difficulty d, int gameIndex) {
        Board board = new Board();
        board.init();
        Color side = Color.RED;
        ChessAI red = new ChessAI(d);
        ChessAI black = new ChessAI(d);
        red.setSoftTimeLimitMs(50);
        red.setHardTimeLimitMs(100);
        black.setSoftTimeLimitMs(50);
        black.setHardTimeLimitMs(100);
        red.setRandomSeed(1000L + gameIndex * 2L + d.ordinal());
        black.setRandomSeed(2000L + gameIndex * 2L + d.ordinal());

        for (int ply = 0; ply < 10; ply++) {
            List<Move> legal = MoveValidator.getAllLegalMoves(board, side);
            if (legal.isEmpty()) break;
            ChessAI ai = side == Color.RED ? red : black;
            Move m = ai.getBestMove(board, side);
            assertNotNull(m, "存在合法着法时不应返回 null");
            final Move chosen = m;
            assertTrue(legal.stream().anyMatch(x -> x.equals(chosen)),
                    d + " 自对弈产生非法着法: " + chosen);
            m.execute(board);
            side = side.opposite();
        }
    }
}
