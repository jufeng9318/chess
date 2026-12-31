package com.chess.store;

import com.chess.game.GameRecord;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 棋谱文件读写（.xq.json）与最近一局自动保存。
 */
public final class RecordStore {
    private static final Path RECENT = Paths.get(System.getProperty("user.home"), ".xiangqi", "recent.xq.json");

    private RecordStore() {
    }

    public static void save(Path file, GameRecord record) throws IOException {
        Path abs = file.toAbsolutePath();
        if (abs.getParent() != null) Files.createDirectories(abs.getParent());
        Files.writeString(abs, record.toJson(), StandardCharsets.UTF_8);
    }

    public static GameRecord load(Path file) throws IOException {
        String json = Files.readString(file, StandardCharsets.UTF_8);
        return GameRecord.fromJson(json);
    }

    public static void saveRecent(GameRecord record) {
        try {
            save(RECENT, record);
        } catch (Exception ignored) {
        }
    }

    public static GameRecord loadRecent() {
        try {
            if (Files.exists(RECENT)) return load(RECENT);
        } catch (Exception ignored) {
        }
        return null;
    }
}
