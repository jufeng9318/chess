package com.chess.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 残局闯关进度持久化：每关记录最佳星级与对应提示次数。
 * 文件格式（~/.xiangqi/puzzle-progress.properties）：id=stars,hints
 */
public final class PuzzleProgressStore {
    private static final Path FILE = Paths.get(System.getProperty("user.home"), ".xiangqi", "puzzle-progress.properties");

    private PuzzleProgressStore() {
    }

    public static final class Progress {
        public int stars;
        public int hints;

        public Progress(int stars, int hints) {
            this.stars = stars;
            this.hints = hints;
        }
    }

    public static Map<String, Progress> load() {
        Map<String, Progress> map = new LinkedHashMap<>();
        try {
            if (!Files.exists(FILE)) return map;
            List<String> lines = Files.readAllLines(FILE, StandardCharsets.UTF_8);
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int idx = line.indexOf('=');
                if (idx <= 0) continue;
                String id = line.substring(0, idx).trim();
                String value = line.substring(idx + 1).trim();
                String[] parts = value.split(",");
                if (parts.length < 1) continue;
                try {
                    int stars = Integer.parseInt(parts[0].trim());
                    int hints = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;
                    map.put(id, new Progress(stars, hints));
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return map;
    }

    public static void save(Map<String, Progress> map) {
        try {
            Path abs = FILE.toAbsolutePath();
            if (abs.getParent() != null) Files.createDirectories(abs.getParent());
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Progress> e : map.entrySet()) {
                sb.append(e.getKey()).append('=')
                        .append(e.getValue().stars).append(',')
                        .append(e.getValue().hints).append('\n');
            }
            Files.writeString(abs, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    /** 仅当本次成绩更优（星更多，或同星提示更少）时更新 */
    public static void record(Map<String, Progress> map, String id, int stars, int hints) {
        Progress old = map.get(id);
        if (old == null || stars > old.stars || (stars == old.stars && hints < old.hints)) {
            map.put(id, new Progress(stars, hints));
        }
    }
}
