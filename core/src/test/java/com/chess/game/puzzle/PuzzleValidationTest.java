package com.chess.game.puzzle;

import com.chess.game.MoveRecord;
import com.chess.model.*;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 校验 classic.txt 中每一关的解法：逐步合法、最终对方无合法着法、玩家步数不超限。
 */
class PuzzleValidationTest {

    private static String fenSide(String fen) {
        String[] parts = fen.trim().split("\\s+");
        return parts.length > 1 ? parts[1] : "r";
    }

    @Test
    void allPuzzlesHaveValidSolutions() throws Exception {
        String text;
        try (var in = getClass().getResourceAsStream("/puzzles/classic.txt")) {
            assertNotNull(in);
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<Puzzle> puzzles = PuzzleCodec.parse(text);
        assertTrue(puzzles.size() >= 10 && puzzles.size() <= 20);

        for (Puzzle p : puzzles) {
            Board board = FenCodec.parse(p.fen);
            Color side = FenCodec.parseSide(fenSide(p.fen));
            int playerMoves = 0;

            for (int i = 0; i < p.solution.size(); i++) {
                MoveRecord mr = p.solution.get(i);
                Move legal = null;
                for (Move m : MoveValidator.getAllLegalMoves(board, side)) {
                    if (m.fromRow == mr.fromRow && m.fromCol == mr.fromCol
                            && m.toRow == mr.toRow && m.toCol == mr.toCol) {
                        legal = m;
                        break;
                    }
                }
                assertNotNull(legal, "关卡 " + p.id + " 第 " + (i + 1) + " 步解法非法: "
                        + mr.fromRow + "," + mr.fromCol + "->" + mr.toRow + "," + mr.toCol);
                if (side == p.player) playerMoves++;
                legal.execute(board);
                side = side.opposite();
            }

            assertTrue(playerMoves <= p.moveLimit,
                    "关卡 " + p.id + " 玩家步数 " + playerMoves + " 超过上限 " + p.moveLimit);
            assertNotEquals(p.player, side, "关卡 " + p.id + " 最后一步应由玩家走子");
            assertTrue(MoveValidator.getAllLegalMoves(board, side).isEmpty(),
                    "关卡 " + p.id + " 解法执行后对方仍有合法着法");
        }
    }
}
