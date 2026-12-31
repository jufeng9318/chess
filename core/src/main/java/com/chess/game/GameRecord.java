package com.chess.game;

import com.chess.model.Board;
import com.chess.model.Color;
import com.chess.model.FenCodec;
import com.chess.model.Move;
import com.chess.model.MoveValidator;
import com.chess.model.Piece;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一局棋的棋谱模型（纯数据，无 IO 依赖），支持 JSON 序列化与合法性校验。
 */
public class GameRecord {
    public static final String VERSION = "1";
    public static final String RESULT_RED_WIN = "RED_WIN";
    public static final String RESULT_BLACK_WIN = "BLACK_WIN";
    public static final String RESULT_DRAW = "DRAW";
    public static final String RESULT_UNFINISHED = "UNFINISHED";

    public String version = VERSION;
    public String initialFen;
    public List<MoveRecord> moves = new ArrayList<>();
    public String difficulty = "MEDIUM";
    public String result = RESULT_UNFINISHED;
    public String createdAt = "";

    public GameRecord() {
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"version\": \"").append(escape(version)).append("\",\n");
        sb.append("  \"initialFen\": \"").append(escape(initialFen)).append("\",\n");
        sb.append("  \"difficulty\": \"").append(escape(difficulty)).append("\",\n");
        sb.append("  \"result\": \"").append(escape(result)).append("\",\n");
        sb.append("  \"createdAt\": \"").append(escape(createdAt)).append("\",\n");
        sb.append("  \"moves\": [");
        for (int i = 0; i < moves.size(); i++) {
            MoveRecord m = moves.get(i);
            if (i > 0) sb.append(',');
            sb.append("\n    {\"fromRow\":").append(m.fromRow)
                    .append(",\"fromCol\":").append(m.fromCol)
                    .append(",\"toRow\":").append(m.toRow)
                    .append(",\"toCol\":").append(m.toCol)
                    .append(",\"notation\":\"").append(escape(m.notation)).append('"')
                    .append(",\"captured\":");
            if (m.captured == null) sb.append("null");
            else sb.append('"').append(escape(m.captured)).append('"');
            sb.append('}');
        }
        if (!moves.isEmpty()) sb.append("\n  ");
        sb.append("]\n}");
        return sb.toString();
    }

    /** 解析 JSON 并执行完整合法性校验；任何错误抛出 IllegalArgumentException */
    public static GameRecord fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("棋谱内容为空");
        }
        Object root;
        try {
            root = new MiniJson(json).parse();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("棋谱 JSON 格式错误: " + e.getMessage());
        }
        if (!(root instanceof Map)) {
            throw new IllegalArgumentException("棋谱根节点应为 JSON 对象");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> obj = (Map<String, Object>) root;

        GameRecord record = new GameRecord();
        record.version = str(obj.get("version"));
        record.initialFen = str(obj.get("initialFen"));
        record.difficulty = str(obj.get("difficulty"));
        record.result = str(obj.get("result"));
        record.createdAt = str(obj.get("createdAt"));
        if (record.version == null || record.version.isEmpty()) record.version = VERSION;
        if (record.difficulty == null || record.difficulty.isEmpty()) record.difficulty = "MEDIUM";
        if (record.result == null || record.result.isEmpty()) record.result = RESULT_UNFINISHED;
        if (record.createdAt == null) record.createdAt = "";

        Object movesObj = obj.get("moves");
        if (!(movesObj instanceof List)) {
            throw new IllegalArgumentException("棋谱缺少 moves 数组");
        }
        for (Object item : (List<?>) movesObj) {
            if (!(item instanceof Map)) throw new IllegalArgumentException("moves 元素格式错误");
            @SuppressWarnings("unchecked")
            Map<String, Object> mo = (Map<String, Object>) item;
            MoveRecord mr = new MoveRecord();
            mr.fromRow = integer(mo.get("fromRow"));
            mr.fromCol = integer(mo.get("fromCol"));
            mr.toRow = integer(mo.get("toRow"));
            mr.toCol = integer(mo.get("toCol"));
            mr.notation = str(mo.get("notation"));
            mr.captured = str(mo.get("captured"));
            record.moves.add(mr);
        }
        record.validate();
        return record;
    }

    /** 校验版本、FEN、枚举字段与每一步着法合法性 */
    public void validate() {
        if (!VERSION.equals(version)) {
            throw new IllegalArgumentException("不支持的棋谱版本: " + version);
        }
        if (initialFen == null || initialFen.trim().isEmpty()) {
            throw new IllegalArgumentException("棋谱缺少 initialFen");
        }
        if (!isDifficulty(difficulty)) {
            throw new IllegalArgumentException("非法难度字段: " + difficulty);
        }
        if (!isResult(result)) {
            throw new IllegalArgumentException("非法结果字段: " + result);
        }
        Board board = FenCodec.parse(initialFen);
        Color side = FenCodec.parseSide(sideOf(initialFen));
        if (moves == null) throw new IllegalArgumentException("moves 为空");
        for (int i = 0; i < moves.size(); i++) {
            MoveRecord mr = moves.get(i);
            int step = i + 1;
            if (mr.fromRow < 0 || mr.fromRow >= Board.ROWS || mr.fromCol < 0 || mr.fromCol >= Board.COLS
                    || mr.toRow < 0 || mr.toRow >= Board.ROWS || mr.toCol < 0 || mr.toCol >= Board.COLS) {
                throw new IllegalArgumentException("第 " + step + " 步坐标越界");
            }
            Piece piece = board.get(mr.fromRow, mr.fromCol);
            if (piece == null) {
                throw new IllegalArgumentException("第 " + step + " 步起始格无棋子");
            }
            if (piece.color != side) {
                throw new IllegalArgumentException("第 " + step + " 步走子方与轮走方不符");
            }
            Move legal = null;
            for (Move m : MoveValidator.getAllLegalMoves(board, side)) {
                if (m.fromRow == mr.fromRow && m.fromCol == mr.fromCol
                        && m.toRow == mr.toRow && m.toCol == mr.toCol) {
                    legal = m;
                    break;
                }
            }
            if (legal == null) {
                throw new IllegalArgumentException("第 " + step + " 步着法非法");
            }
            legal.execute(board);
            side = side.opposite();
        }
    }

    /** 返回执行前 ply 步后的棋盘（ply=0 为初始局面） */
    public Board boardAtPly(int ply) {
        if (ply < 0 || ply > moves.size()) {
            throw new IllegalArgumentException("步数越界: " + ply);
        }
        Board board = FenCodec.parse(initialFen);
        for (int i = 0; i < ply; i++) {
            MoveRecord mr = moves.get(i);
            Piece piece = board.get(mr.fromRow, mr.fromCol);
            if (piece == null) throw new IllegalArgumentException("第 " + (i + 1) + " 步起始格无棋子");
            new Move(piece, mr.toRow, mr.toCol).execute(board);
        }
        return board;
    }

    /** 返回执行前 ply 步后的轮走方 */
    public Color sideAtPly(int ply) {
        if (ply < 0 || ply > moves.size()) {
            throw new IllegalArgumentException("步数越界: " + ply);
        }
        Color side = FenCodec.parseSide(sideOf(initialFen));
        for (int i = 0; i < ply; i++) side = side.opposite();
        return side;
    }

    public String sideField() {
        return sideOf(initialFen);
    }

    private static String sideOf(String fen) {
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 2) return "r";
        return parts[1];
    }

    private static boolean isDifficulty(String s) {
        return "EASY".equals(s) || "MEDIUM".equals(s) || "HARD".equals(s) || "EXTERNAL".equals(s);
    }

    private static boolean isResult(String s) {
        return RESULT_RED_WIN.equals(s) || RESULT_BLACK_WIN.equals(s)
                || RESULT_DRAW.equals(s) || RESULT_UNFINISHED.equals(s);
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static int integer(Object o) {
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) {
            try {
                return Integer.parseInt((String) o);
            } catch (NumberFormatException ignored) {
            }
        }
        throw new IllegalArgumentException("期望整数字段");
    }

    private static String escape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 极简 JSON 解析器（仅支持标准 JSON 值，足够解析棋谱） */
    private static final class MiniJson {
        private final String s;
        private int pos;

        MiniJson(String s) {
            this.s = s;
        }

        Object parse() {
            Object v = parseValue();
            skipWs();
            if (pos != s.length()) throw new IllegalArgumentException("JSON 尾部存在多余内容");
            return v;
        }

        private void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        private Object parseValue() {
            skipWs();
            if (pos >= s.length()) throw new IllegalArgumentException("JSON 意外结束");
            char c = s.charAt(pos);
            switch (c) {
                case '{': return parseObject();
                case '[': return parseArray();
                case '"': return parseString();
                case 't': expect("true"); return Boolean.TRUE;
                case 'f': expect("false"); return Boolean.FALSE;
                case 'n': expect("null"); return null;
                default: return parseNumber();
            }
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // {
            skipWs();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != '"') {
                    throw new IllegalArgumentException("对象键应为字符串");
                }
                String key = parseString();
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != ':') {
                    throw new IllegalArgumentException("缺少冒号");
                }
                pos++;
                map.put(key, parseValue());
                skipWs();
                if (pos >= s.length()) throw new IllegalArgumentException("对象未闭合");
                char c = s.charAt(pos++);
                if (c == '}') return map;
                if (c != ',') throw new IllegalArgumentException("对象分隔符错误");
            }
        }

        private List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            pos++; // [
            skipWs();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (pos >= s.length()) throw new IllegalArgumentException("数组未闭合");
                char c = s.charAt(pos++);
                if (c == ']') return list;
                if (c != ',') throw new IllegalArgumentException("数组分隔符错误");
            }
        }

        private String parseString() {
            pos++; // "
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= s.length()) throw new IllegalArgumentException("转义不完整");
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > s.length()) throw new IllegalArgumentException("unicode 转义不完整");
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("未知转义: \\" + e);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("字符串未闭合");
        }

        private Object parseNumber() {
            int start = pos;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') pos++;
                else break;
            }
            if (start == pos) throw new IllegalArgumentException("非法 JSON 值");
            String num = s.substring(start, pos);
            try {
                if (num.contains(".") || num.contains("e") || num.contains("E")) {
                    return Double.parseDouble(num);
                }
                return Long.parseLong(num);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("非法数字: " + num);
            }
        }

        private void expect(String literal) {
            if (!s.startsWith(literal, pos)) throw new IllegalArgumentException("非法字面量");
            pos += literal.length();
        }
    }
}
