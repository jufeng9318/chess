package com.chess.game.puzzle;

import com.chess.ai.Difficulty;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 残局关卡库：解析文本后按 id 索引，并支持按难度分组。
 */
public class PuzzleLibrary {
    private final List<Puzzle> puzzles;
    private final Map<String, Puzzle> byId;

    public PuzzleLibrary(List<Puzzle> puzzles) {
        this.puzzles = new ArrayList<>(puzzles);
        this.byId = new LinkedHashMap<>();
        for (Puzzle p : this.puzzles) {
            if (byId.containsKey(p.id)) {
                throw new IllegalArgumentException("关卡 id 重复: " + p.id);
            }
            byId.put(p.id, p);
        }
    }

    public static PuzzleLibrary fromText(String text) {
        return new PuzzleLibrary(PuzzleCodec.parse(text));
    }

    public List<Puzzle> getAll() {
        return Collections.unmodifiableList(puzzles);
    }

    public List<Puzzle> byDifficulty(Difficulty difficulty) {
        List<Puzzle> list = new ArrayList<>();
        for (Puzzle p : puzzles) {
            if (p.difficulty == difficulty) list.add(p);
        }
        return list;
    }

    public Puzzle findById(String id) {
        return byId.get(id);
    }

    public int size() {
        return puzzles.size();
    }
}
