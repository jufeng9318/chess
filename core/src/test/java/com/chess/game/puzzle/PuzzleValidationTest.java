package com.chess.game.puzzle;

import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.FenCodec;
import com.chess.model.Move;
import com.chess.model.MoveValidator;
import com.chess.model.Piece;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 校验关卡库数据：解法每一步合法，最终对方无合法着法，且玩家步数不超限。 */
class PuzzleValidationTest {

    @Test
    void allPuzzlesAreValid() {
        PuzzleLibrary library = PuzzleLibrary.loadDefault();
        List<Puzzle> puzzles = library.getAll();
        assertTrue(puzzles.size() >= 10 && puzzles.size() <= 20,
                "关卡数量应在 10–20 之间，实际为 " + puzzles.size());
        for (Puzzle p : puzzles) {
            validatePuzzle(p);
        }
    }

    private void validatePuzzle(Puzzle p) {
        Board board = FenCodec.parse(p.fen);
        String[] fenParts = p.fen.trim().split("\\s+");
        Color side = FenCodec.parseSide(fenParts.length > 1 ? fenParts[1] : "r");
        int playerMoves = 0;
        Color lastMover = null;
        for (int i = 0; i < p.solution.size(); i++) {
            Puzzle.PuzzleMove pm = p.solution.get(i);
            String where = "关卡 " + p.id + " 第 " + (i + 1) + " 步 (" + pm + ")";
            Piece piece = board.get(pm.fromRow, pm.fromCol);
            assertNotNull(piece, where + " 起点无棋子");
            assertEquals(side, piece.color, where + " 不是当前走子方棋子");
            List<Move> legal = MoveValidator.filterMovesCausingOwnCheck(
                    board, MoveValidator.getLegalMoves(board, piece));
            Move actual = null;
            for (Move m : legal) {
                if (m.toRow == pm.toRow && m.toCol == pm.toCol) {
                    actual = m;
                    break;
                }
            }
            assertNotNull(actual, where + " 非法着法");
            actual.execute(board);
            if (side == p.playerColor) playerMoves++;
            lastMover = side;
            side = side.opposite();
        }
        assertTrue(playerMoves <= p.moveLimit,
                "关卡 " + p.id + " 玩家步数 " + playerMoves + " 超过上限 " + p.moveLimit);
        assertTrue(MoveValidator.getAllLegalMoves(board, side).isEmpty(),
                "关卡 " + p.id + " 解法结束后对方仍有合法着法");
        assertEquals(p.playerColor, lastMover,
                "关卡 " + p.id + " 最后一步应由玩家完成");
    }
}
