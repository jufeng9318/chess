package com.chess.game.puzzle;

import com.chess.ai.Difficulty;
import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.FenCodec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 残局关卡行式文本解析器，兼容 TeaVM（不依赖 JSON 解析器）。
 * 字段：id / title / source / fen / player / moveLimit / solution / hint / difficulty。
 */
public final class PuzzleCodec {
    private PuzzleCodec() {
    }

    public static List<Puzzle> parse(String text) {
        if (text == null) throw new IllegalArgumentException("关卡文本不能为空");
        List<Puzzle> puzzles = new ArrayList<>();
        Map<String, String> fields = new LinkedHashMap<>();
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) {
                flush(fields, puzzles);
                fields.clear();
                continue;
            }
            if (line.startsWith("#")) continue;
            int idx = line.indexOf(':');
            if (idx <= 0) {
                throw new IllegalArgumentException("关卡字段格式错误: " + line);
            }
            fields.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
        }
        flush(fields, puzzles);
        return puzzles;
    }

    private static void flush(Map<String, String> fields, List<Puzzle> out) {
        if (fields.isEmpty()) return;
        String id = fields.getOrDefault("id", "未知关卡");
        try {
            String fen = fields.get("fen");
            if (fen == null || fen.isEmpty()) {
                throw new IllegalArgumentException("缺少 fen 字段");
            }
            String solutionText = fields.get("solution");
            if (solutionText == null || solutionText.isEmpty()) {
                throw new IllegalArgumentException("缺少 solution 字段");
            }
            String limitText = fields.get("moveLimit");
            if (limitText == null || limitText.isEmpty()) {
                throw new IllegalArgumentException("缺少 moveLimit 字段");
            }

            Board parsed = FenCodec.parse(fen);
            if (parsed == null) throw new IllegalArgumentException("FEN 解析失败");

            String playerText = fields.getOrDefault("player", "RED").toUpperCase();
            Color player;
            if ("RED".equals(playerText)) player = Color.RED;
            else if ("BLACK".equals(playerText)) player = Color.BLACK;
            else throw new IllegalArgumentException("player 应为 RED 或 BLACK: " + playerText);

            int moveLimit = Integer.parseInt(limitText);
            if (moveLimit <= 0) throw new IllegalArgumentException("moveLimit 必须大于 0");

            String diffText = fields.getOrDefault("difficulty", "MEDIUM").toUpperCase();
            Difficulty difficulty;
            try {
                difficulty = Difficulty.valueOf(diffText);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("difficulty 非法: " + diffText);
            }

            List<Puzzle.PuzzleMove> solution = parseSolution(solutionText);
            out.add(new Puzzle(id, fields.get("title"), fields.get("source"), fen,
                    player, moveLimit, solution, fields.get("hint"), difficulty));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("关卡 " + id + " 数据非法: " + ex.getMessage(), ex);
        }
    }

    private static List<Puzzle.PuzzleMove> parseSolution(String text) {
        List<Puzzle.PuzzleMove> moves = new ArrayList<>();
        String[] parts = text.split(";");
        for (String part : parts) {
            String token = part.trim();
            if (token.isEmpty()) continue;
            String[] coords = token.split(",");
            if (coords.length != 4) {
                throw new IllegalArgumentException("solution 着法格式应为 r,c,r,c: " + token);
            }
            int[] v = new int[4];
            for (int i = 0; i < 4; i++) {
                try {
                    v[i] = Integer.parseInt(coords[i].trim());
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("solution 坐标不是数字: " + token);
                }
            }
            if (v[0] < 0 || v[0] >= Board.ROWS || v[1] < 0 || v[1] >= Board.COLS
                    || v[2] < 0 || v[2] >= Board.ROWS || v[3] < 0 || v[3] >= Board.COLS) {
                throw new IllegalArgumentException("solution 坐标越界: " + token);
            }
            moves.add(new Puzzle.PuzzleMove(v[0], v[1], v[2], v[3]));
        }
        if (moves.isEmpty()) throw new IllegalArgumentException("solution 不能为空");
        return moves;
    }
}
