package com.chess.game.puzzle;

import com.chess.ai.Difficulty;
import com.chess.game.MoveRecord;
import com.chess.model.Color;
import com.chess.model.FenCodec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 残局关卡文本解析器。
 * 格式：空行分隔关卡，# 开头为注释，每关为 key: value 行：
 * id / title / source / fen / player(RED|BLACK) / moveLimit / solution / hint / difficulty(可选)。
 */
public final class PuzzleCodec {
    private PuzzleCodec() {
    }

    public static List<Puzzle> parse(String text) {
        List<Puzzle> result = new ArrayList<>();
        if (text == null) return result;

        List<String> block = new ArrayList<>();
        String[] lines = text.split("\\r?\\n", -1);
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("#")) continue;
            if (line.isEmpty()) {
                if (!block.isEmpty()) {
                    result.add(parseBlock(block));
                    block.clear();
                }
            } else {
                block.add(line);
            }
        }
        if (!block.isEmpty()) result.add(parseBlock(block));
        return result;
    }

    private static Puzzle parseBlock(List<String> block) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String line : block) {
            int idx = line.indexOf(':');
            if (idx <= 0) {
                throw new IllegalArgumentException("关卡格式错误（缺少冒号）: " + line);
            }
            String key = line.substring(0, idx).trim();
            String value = line.substring(idx + 1).trim();
            map.put(key, value);
        }
        String id = map.getOrDefault("id", "?");
        try {
            Puzzle p = new Puzzle();
            p.id = require(map, "id", id);
            p.title = map.getOrDefault("title", "残局 " + p.id);
            p.source = map.getOrDefault("source", "");
            p.fen = require(map, "fen", id);
            p.player = parsePlayer(require(map, "player", id), id);
            p.moveLimit = parsePositiveInt(require(map, "moveLimit", id), "moveLimit", id);
            p.solution = parseSolution(require(map, "solution", id), id);
            p.hint = map.getOrDefault("hint", "");
            String diff = map.getOrDefault("difficulty", "MEDIUM").toUpperCase();
            p.difficulty = switch (diff) {
                case "EASY" -> Difficulty.EASY;
                case "HARD" -> Difficulty.HARD;
                case "MEDIUM" -> Difficulty.MEDIUM;
                default -> throw new IllegalArgumentException("关卡 " + id + " difficulty 非法: " + diff);
            };
            // 校验 FEN 合法
            FenCodec.parse(p.fen);
            if (p.solution.isEmpty()) {
                throw new IllegalArgumentException("关卡 " + id + " solution 为空");
            }
            return p;
        } catch (IllegalArgumentException e) {
            String msg = e.getMessage();
            if (msg != null && msg.contains("关卡 " + id)) throw e;
            throw new IllegalArgumentException("关卡 " + id + " 解析失败: " + msg, e);
        }
    }

    private static String require(Map<String, String> map, String key, String id) {
        String v = map.get(key);
        if (v == null || v.isEmpty()) {
            throw new IllegalArgumentException("关卡 " + id + " 缺少字段: " + key);
        }
        return v;
    }

    private static Color parsePlayer(String value, String id) {
        if ("RED".equalsIgnoreCase(value)) return Color.RED;
        if ("BLACK".equalsIgnoreCase(value)) return Color.BLACK;
        throw new IllegalArgumentException("关卡 " + id + " player 非法: " + value);
    }

    private static int parsePositiveInt(String value, String field, String id) {
        try {
            int n = Integer.parseInt(value);
            if (n <= 0) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("关卡 " + id + " " + field + " 非法: " + value);
        }
    }

    private static List<MoveRecord> parseSolution(String value, String id) {
        List<MoveRecord> moves = new ArrayList<>();
        String[] parts = value.split(";");
        int step = 0;
        for (String part : parts) {
            String s = part.trim();
            if (s.isEmpty()) continue;
            step++;
            String[] nums = s.split(",");
            if (nums.length != 4) {
                throw new IllegalArgumentException("关卡 " + id + " solution 第 " + step + " 步格式错误: " + s);
            }
            try {
                int fr = Integer.parseInt(nums[0].trim());
                int fc = Integer.parseInt(nums[1].trim());
                int tr = Integer.parseInt(nums[2].trim());
                int tc = Integer.parseInt(nums[3].trim());
                if (fr < 0 || fr > 9 || fc < 0 || fc > 8 || tr < 0 || tr > 9 || tc < 0 || tc > 8) {
                    throw new NumberFormatException();
                }
                moves.add(new MoveRecord(fr, fc, tr, tc, null, null));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("关卡 " + id + " solution 第 " + step + " 步坐标非法: " + s);
            }
        }
        return moves;
    }
}
