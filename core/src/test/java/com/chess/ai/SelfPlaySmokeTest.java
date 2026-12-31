package com.chess.ai;

import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.Move;
import com.chess.model.MoveValidator;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** AI 自对弈冒烟：各难度均不出现非法着法、异常或死循环。 */
class SelfPlaySmokeTest {

    @Test
    void selfPlayProducesOnlyLegalMovesAtEveryDifficulty() {
        for (Difficulty d : Difficulty.values()) {
            for (int game = 0; game < 2; game++) {
                Board board = new Board();
                board.init();
                Color side = Color.RED;
                ChessAI red = new ChessAI(d, 1000L + d.ordinal() + game);
                ChessAI black = new ChessAI(d, 2000L + d.ordinal() + game);
                red.setSoftTimeLimitMs(50);
                black.setSoftTimeLimitMs(50);

                for (int ply = 0; ply < 12; ply++) {
                    List<Move> legal = MoveValidator.getAllLegalMoves(board, side);
                    if (legal.isEmpty()) break;

                    ChessAI ai = side == Color.RED ? red : black;
                    Move move = ai.getBestMove(board, side);
                    assertNotNull(move, d + " game " + game + " 返回空着法");
                    assertTrue(legal.contains(move),
                            d + " game " + game + " 返回非法着法: " + move);

                    move.execute(board);
                    side = side.opposite();
                }
            }
        }
    }
}
