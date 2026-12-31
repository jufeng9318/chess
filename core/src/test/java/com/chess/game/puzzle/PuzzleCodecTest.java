package com.chess.game.puzzle;

import com.chess.ai.Difficulty;
import com.chess.model.Color;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PuzzleCodecTest {

    @Test
    void parseSampleBlock() {
        String text = "# comment\n"
                + "id: 001\n"
                + "title: 双车错\n"
                + "source: 适情雅趣\n"
                + "fen: 4k4/9/R8/8R/9/9/9/9/9/3K5 w - - 0 1\n"
                + "player: RED\n"
                + "moveLimit: 3\n"
                + "solution: 2,0,2,4;0,4,0,3;3,8,3,3\n"
                + "hint: 先用双车封锁将门\n"
                + "difficulty: HARD\n";
        List<Puzzle> list = PuzzleCodec.parse(text);
        assertEquals(1, list.size());
        Puzzle p = list.get(0);
        assertEquals("001", p.id);
        assertEquals("双车错", p.title);
        assertEquals("适情雅趣", p.source);
        assertEquals(Color.RED, p.player);
        assertEquals(3, p.moveLimit);
        assertEquals(Difficulty.HARD, p.difficulty);
        assertEquals(3, p.solution.size());
        assertEquals(2, p.solution.get(0).fromRow);
        assertEquals(0, p.solution.get(0).fromCol);
        assertEquals(2, p.solution.get(0).toRow);
        assertEquals(4, p.solution.get(0).toCol);
        assertEquals("先用双车封锁将门", p.hint);
    }

    @Test
    void parseBlackPlayerAndDefaultDifficulty() {
        String text = "id: 009\n"
                + "fen: 4k4/9/9/9/9/9/P8/4p4/r8/3pKp3 r - 0 1\n"
                + "player: BLACK\n"
                + "moveLimit: 1\n"
                + "solution: 6,0,5,0;8,0,8,4\n";
        List<Puzzle> list = PuzzleCodec.parse(text);
        assertEquals(1, list.size());
        assertEquals(Color.BLACK, list.get(0).player);
        assertEquals(Difficulty.MEDIUM, list.get(0).difficulty);
    }

    @Test
    void missingFenOrSolutionReportsId() {
        String noFen = "id: 777\nplayer: RED\nmoveLimit: 1\nsolution: 1,0,1,1\n";
        IllegalArgumentException e1 = assertThrows(IllegalArgumentException.class, () -> PuzzleCodec.parse(noFen));
        assertTrue(e1.getMessage().contains("777"));
        assertTrue(e1.getMessage().contains("fen"));

        String noSolution = "id: 888\nfen: 4k4/9/9/9/9/9/9/9/9/3K5 r - 0 1\nplayer: RED\nmoveLimit: 1\n";
        IllegalArgumentException e2 = assertThrows(IllegalArgumentException.class, () -> PuzzleCodec.parse(noSolution));
        assertTrue(e2.getMessage().contains("888"));
        assertTrue(e2.getMessage().contains("solution"));
    }

    @Test
    void invalidFieldsRejected() {
        String badCoord = "id: 123\nfen: 4k4/9/9/9/9/9/9/9/9/3K5 r - 0 1\nplayer: RED\nmoveLimit: 1\nsolution: 1,2,3\n";
        assertThrows(IllegalArgumentException.class, () -> PuzzleCodec.parse(badCoord));

        String badPlayer = "id: 124\nfen: 4k4/9/9/9/9/9/9/9/9/3K5 r - 0 1\nplayer: GREEN\nmoveLimit: 1\nsolution: 1,0,1,1\n";
        assertThrows(IllegalArgumentException.class, () -> PuzzleCodec.parse(badPlayer));

        String badFen = "id: 125\nfen: not-a-fen\nplayer: RED\nmoveLimit: 1\nsolution: 1,0,1,1\n";
        assertThrows(IllegalArgumentException.class, () -> PuzzleCodec.parse(badFen));
    }

    @Test
    void libraryGroupsByDifficultyAndRejectsDuplicates() throws Exception {
        String text;
        try (var in = getClass().getResourceAsStream("/puzzles/classic.txt")) {
            assertNotNull(in, "缺少 classic.txt 资源");
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        PuzzleLibrary lib = PuzzleLibrary.fromText(text);
        assertTrue(lib.size() >= 10 && lib.size() <= 20, "关卡数应在 10-20 之间");
        assertNotNull(lib.findById("001"));
        assertTrue(lib.byDifficulty(Difficulty.EASY).size() > 0);
        assertTrue(lib.byDifficulty(Difficulty.MEDIUM).size() > 0);
        assertTrue(lib.byDifficulty(Difficulty.HARD).size() > 0);

        String dup = "id: 001\nfen: 4k4/9/9/9/9/9/9/9/9/3K5 r - 0 1\nplayer: RED\nmoveLimit: 1\nsolution: 1,0,1,1\n\n"
                + "id: 001\nfen: 4k4/9/9/9/9/9/9/9/9/3K5 r - 0 1\nplayer: RED\nmoveLimit: 1\nsolution: 1,0,1,1\n";
        assertThrows(IllegalArgumentException.class, () -> PuzzleLibrary.fromText(dup));
    }
}
