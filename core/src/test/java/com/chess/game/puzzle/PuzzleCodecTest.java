package com.chess.game.puzzle;

import com.chess.ai.Difficulty;
import com.chess.model.Color;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PuzzleCodecTest {

    private static final String SAMPLE = """
            # 示例关卡
            id: 001
            title: 双车错
            source: 适情雅趣
            fen: 4k4/9/5R3/R8/9/9/9/9/9/3K5 r - - 0 1
            player: RED
            moveLimit: 3
            difficulty: MEDIUM
            solution: 2,3,2,4;0,4,0,3;3,8,3,3
            hint: 先用一车控制将门

            id: 002
            title: 黑方关卡
            source: 梅花谱
            fen: 3k5/9/9/9/9/9/3n5/5rn2/9/5K3 r - - 0 1
            player: BLACK
            moveLimit: 2
            difficulty: HARD
            solution: 9,3,9,4;7,3,9,3
            hint: 沉车将杀
            """;

    @Test
    void parsesMultiplePuzzlesAndFields() {
        List<Puzzle> puzzles = PuzzleCodec.parse(SAMPLE);
        assertEquals(2, puzzles.size());

        Puzzle p = puzzles.get(0);
        assertEquals("001", p.id);
        assertEquals("双车错", p.title);
        assertEquals("适情雅趣", p.source);
        assertEquals(Color.RED, p.playerColor);
        assertEquals(3, p.moveLimit);
        assertEquals(Difficulty.MEDIUM, p.difficulty);
        assertEquals(3, p.solution.size());
        assertTrue(p.solution.get(0).matchesCoords(2, 3, 2, 4));
        assertEquals("先用一车控制将门", p.hint);

        Puzzle black = puzzles.get(1);
        assertEquals(Color.BLACK, black.playerColor);
        assertEquals(Difficulty.HARD, black.difficulty);
        assertEquals(2, black.solution.size());
    }

    @Test
    void missingFenThrowsWithPuzzleId() {
        String text = "id: 009\nsolution: 1,0,0,0\nmoveLimit: 2\n";
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> PuzzleCodec.parse(text));
        assertTrue(ex.getMessage().contains("009"));
        assertTrue(ex.getMessage().contains("fen"));
    }

    @Test
    void missingSolutionThrowsWithPuzzleId() {
        String text = "id: 010\nfen: 4k4/9/9/9/9/9/9/9/9/3K5 r - - 0 1\nmoveLimit: 2\n";
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> PuzzleCodec.parse(text));
        assertTrue(ex.getMessage().contains("010"));
        assertTrue(ex.getMessage().contains("solution"));
    }

    @Test
    void invalidSolutionFormatThrows() {
        String text = "id: 011\nfen: 4k4/9/9/9/9/9/9/9/9/3K5 r - - 0 1\n"
                + "moveLimit: 2\nsolution: 1,2,3\n";
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> PuzzleCodec.parse(text));
        assertTrue(ex.getMessage().contains("011"));
    }

    @Test
    void libraryGroupsByDifficultyAndFindsById() {
        PuzzleLibrary lib = PuzzleLibrary.fromText(SAMPLE);
        assertEquals(2, lib.getAll().size());
        assertNotNull(lib.byId("001"));
        assertNull(lib.byId("999"));
        assertEquals(1, lib.byDifficulty(Difficulty.MEDIUM).size());
        assertEquals(1, lib.byDifficulty(Difficulty.HARD).size());
        assertTrue(lib.byDifficulty(Difficulty.EASY).isEmpty());
        assertEquals(1, lib.byDifficulty().get(Difficulty.MEDIUM).size());
    }

    @Test
    void defaultLibraryLoadsFromClasspath() {
        PuzzleLibrary lib = PuzzleLibrary.loadDefault();
        assertFalse(lib.getAll().isEmpty());
        assertNotNull(lib.byId("001"));
        assertTrue(lib.getAll().stream().anyMatch(p -> p.playerColor == Color.BLACK));
    }
}
