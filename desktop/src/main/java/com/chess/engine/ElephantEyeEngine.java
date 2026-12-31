package com.chess.engine;

import com.chess.ai.ChessEngine;
import com.chess.model.*;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ElephantEye / UCCI 引擎包装器。
 * 通过 UCCI 协议与外部引擎进程通信：
 *   ucci → ucciok；position fen &lt;FEN&gt;；go depth N → bestmove e2e7。
 * 支持可配置路径、读取超时与启动失败回退（由调用方在返回 null 时切回内置引擎）。
 */
public class ElephantEyeEngine implements ChessEngine {
    private static final long HANDSHAKE_TIMEOUT_MS = 5000;
    private static final long MOVE_TIMEOUT_MS = 15000;
    private static final Pattern SCORE_CP = Pattern.compile("score\\s+cp\\s+(-?\\d+)");

    private Process process;
    private BufferedReader reader;
    private PrintWriter writer;
    private boolean initialized = false;
    private final String exePath;
    private final int depth;
    private int lastScore = 0;

    public ElephantEyeEngine(String exePath, int depth) {
        this.exePath = exePath;
        this.depth = Math.max(1, depth);
    }

    public String getExePath() {
        return exePath;
    }

    public int getLastScore() {
        return lastScore;
    }

    /** 测试能否启动并完成 UCCI 握手 */
    public synchronized boolean testConnection() {
        if (initialized) return true;
        return startProcess();
    }

    @Override
    public synchronized Move getBestMove(Board board, Color color) {
        if (!initialized) {
            if (!startProcess()) return null;
        }

        String fen = toFen(board, color);
        try {
            writer.println("position fen " + fen);
            writer.flush();
            writer.println("go depth " + depth);
            writer.flush();

            lastScore = 0;
            long deadline = System.currentTimeMillis() + MOVE_TIMEOUT_MS;
            while (System.currentTimeMillis() < deadline) {
                String line = readLine(deadline);
                if (line == null) break;
                if (line.startsWith("info")) {
                    Matcher m = SCORE_CP.matcher(line);
                    if (m.find()) {
                        try {
                            lastScore = Integer.parseInt(m.group(1));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                if (line.startsWith("bestmove ")) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 2 && !parts[1].equals("none")) {
                        return parseMove(parts[1], board, color);
                    }
                    break;
                }
                if (line.contains("nobestmove")) break;
            }
        } catch (Exception e) {
            System.err.println("[ElephantEye] 错误: " + e.getMessage());
        }
        // 超时或异常：回收进程，下次调用重新启动
        shutdown();
        return null;
    }

    private boolean startProcess() {
        if (exePath == null || exePath.trim().isEmpty()) {
            System.err.println("[ElephantEye] 未配置引擎路径");
            return false;
        }
        Path p = Path.of(exePath);
        if (!Files.isRegularFile(p)) {
            System.err.println("[ElephantEye] 引擎文件不存在: " + exePath);
            return false;
        }
        try {
            process = new ProcessBuilder(exePath).redirectErrorStream(true).start();
            reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            writer = new PrintWriter(new OutputStreamWriter(process.getOutputStream()), true);

            writer.println("ucci");
            writer.flush();

            long deadline = System.currentTimeMillis() + HANDSHAKE_TIMEOUT_MS;
            while (System.currentTimeMillis() < deadline) {
                String line = readLine(deadline);
                if (line == null) break;
                if (line.equals("ucciok")) {
                    initialized = true;
                    System.out.println("[ElephantEye] 初始化成功，引擎路径: " + exePath);
                    return true;
                }
                if (line.contains("unknown") || line.contains("error")) {
                    System.err.println("[ElephantEye] UCCI 初始化失败: " + line);
                    break;
                }
            }
        } catch (Exception e) {
            System.err.println("[ElephantEye] 启动失败: " + e.getMessage());
        }
        shutdown();
        return false;
    }

    /** 带截止时间的按行读取，避免外部引擎无响应时永久阻塞 */
    private String readLine(long deadline) throws IOException, InterruptedException {
        while (System.currentTimeMillis() < deadline) {
            if (reader.ready()) {
                return reader.readLine();
            }
            if (process != null && !process.isAlive()) {
                return null;
            }
            Thread.sleep(10);
        }
        return null;
    }

    @Override
    public void shutdown() {
        try {
            if (writer != null) {
                writer.println("quit");
                writer.flush();
                writer.close();
            }
            if (reader != null) reader.close();
            if (process != null) process.destroy();
        } catch (Exception ignored) {
        }
        process = null;
        reader = null;
        writer = null;
        initialized = false;
    }

    // ===================== FEN 转换 =====================

    public static String toFen(Board board, Color sideToMove) {
        StringBuilder fen = new StringBuilder();

        for (int r = 0; r < Board.ROWS; r++) {
            int empty = 0;
            for (int c = Board.COLS - 1; c >= 0; c--) { // 从右到左
                Piece p = board.get(r, c);
                if (p == null) {
                    empty++;
                } else {
                    if (empty > 0) {
                        fen.append(empty);
                        empty = 0;
                    }
                    fen.append(toFenChar(p));
                }
            }
            if (empty > 0) fen.append(empty);
            if (r < Board.ROWS - 1) fen.append('/');
        }

        fen.append(' ').append(sideToMove == Color.RED ? 'r' : 'b');
        fen.append(" - 0 1");
        return fen.toString();
    }

    private static char toFenChar(Piece p) {
        char ch = switch (p.type) {
            case KING -> 'k';
            case CHARIOT -> 'r';
            case HORSE -> 'n';
            case ELEPHANT -> 'b';
            case ADVISOR -> 'a';
            case CANNON -> 'c';
            case PAWN -> 'p';
        };
        return p.color == Color.RED ? Character.toUpperCase(ch) : ch;
    }

    // ===================== 解析引擎返回的着法 =====================
    // ICCS 坐标：e2e7 → 列 a-i (0-8)，行 0-9

    private static Move parseMove(String moveStr, Board board, Color color) {
        if (moveStr == null || moveStr.length() != 4) return null;
        try {
            int fromCol = moveStr.charAt(0) - 'a';
            int fromRow = moveStr.charAt(1) - '0';
            int toCol = moveStr.charAt(2) - 'a';
            int toRow = moveStr.charAt(3) - '0';
            Piece piece = board.get(fromRow, fromCol);
            if (piece == null || piece.color != color) return null;

            List<Move> legal = MoveValidator.getAllLegalMoves(board, color);
            for (Move m : legal) {
                if (m.fromRow == fromRow && m.fromCol == fromCol
                        && m.toRow == toRow && m.toCol == toCol) {
                    return m;
                }
            }
        } catch (Exception e) {
            System.err.println("[ElephantEye] 解析着法失败: " + moveStr + " -> " + e.getMessage());
        }
        return null;
    }
}
