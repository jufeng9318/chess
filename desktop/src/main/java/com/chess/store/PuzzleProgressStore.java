package com.chess.store;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * 残局闯关进度持久化：~/.xiangqi/puzzle-progress.properties，值格式为 stars,hints。
 */
public class PuzzleProgressStore {
    private static final Path DIR = Paths.get(System.getProperty("user.home"), ".xiangqi");
    private static final Path FILE = DIR.resolve("puzzle-progress.properties");

    private final Properties props = new Properties();

    public PuzzleProgressStore() {
        load();
    }

    private void load() {
        if (!Files.exists(FILE)) return;
        try (InputStream in = Files.newInputStream(FILE)) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("[Puzzle] 读取进度失败: " + e.getMessage());
        }
    }

    public int getStars(String id) {
        String value = props.getProperty(id);
        if (value == null || value.isEmpty()) return 0;
        try {
            String[] parts = value.split(",");
            return Math.max(0, Integer.parseInt(parts[0].trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public boolean isCleared(String id) {
        return getStars(id) > 0;
    }

    public void recordResult(String id, int stars, int hints) {
        if (stars > getStars(id)) {
            props.setProperty(id, stars + "," + Math.max(0, hints));
        }
    }

    public void save() {
        try {
            Files.createDirectories(DIR);
            try (OutputStream out = Files.newOutputStream(FILE)) {
                props.store(out, "xiangqi puzzle progress");
            }
        } catch (IOException e) {
            System.err.println("[Puzzle] 保存进度失败: " + e.getMessage());
        }
    }
}
