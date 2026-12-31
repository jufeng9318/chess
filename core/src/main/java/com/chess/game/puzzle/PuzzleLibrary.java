package com.chess.game.puzzle;

import com.chess.ai.Difficulty;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 残局关卡库：加载默认关卡资源，支持按 id 与难度查询。
 */
public class PuzzleLibrary {
    public static final String RESOURCE = "/puzzles/classic.txt";

    private final List<Puzzle> puzzles;

    public PuzzleLibrary(List<Puzzle> puzzles) {
        this.puzzles = Collections.unmodifiableList(new ArrayList<>(puzzles));
    }

    public static PuzzleLibrary loadDefault() {
        InputStream in = PuzzleLibrary.class.getResourceAsStream(RESOURCE);
        if (in == null) {
            throw new IllegalStateException("找不到残局关卡资源: " + RESOURCE);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
            return fromText(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("读取残局关卡失败: " + e.getMessage(), e);
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }

    public static PuzzleLibrary fromText(String text) {
        return new PuzzleLibrary(PuzzleCodec.parse(text));
    }

    public List<Puzzle> getAll() {
        return puzzles;
    }

    public Puzzle byId(String id) {
        if (id == null) return null;
        for (Puzzle p : puzzles) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public Map<Difficulty, List<Puzzle>> byDifficulty() {
        Map<Difficulty, List<Puzzle>> map = new EnumMap<>(Difficulty.class);
        for (Difficulty d : Difficulty.values()) {
            map.put(d, new ArrayList<>());
        }
        for (Puzzle p : puzzles) {
            map.get(p.difficulty).add(p);
        }
        return map;
    }

    public List<Puzzle> byDifficulty(Difficulty difficulty) {
        List<Puzzle> list = new ArrayList<>();
        for (Puzzle p : puzzles) {
            if (p.difficulty == difficulty) list.add(p);
        }
        return list;
    }
}
