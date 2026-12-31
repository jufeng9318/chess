package com.chess.engine;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * 桌面端外部引擎设置（保存到 ~/.xiangqi/engine.properties）。
 */
public final class EngineSettings {
    private static final Path FILE = Paths.get(System.getProperty("user.home"), ".xiangqi", "engine.properties");

    private static boolean enabled = false;
    private static String enginePath = "";
    private static int engineDepth = 6;

    static {
        load();
    }

    private EngineSettings() {
    }

    public static boolean isExternalEnabled() {
        return enabled;
    }

    public static String getEnginePath() {
        return enginePath;
    }

    public static int getEngineDepth() {
        return engineDepth;
    }

    public static void set(boolean enabled, String path, int depth) {
        EngineSettings.enabled = enabled;
        EngineSettings.enginePath = path == null ? "" : path.trim();
        EngineSettings.engineDepth = Math.max(1, depth);
        save();
    }

    private static void load() {
        if (!Files.exists(FILE)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            p.load(r);
            enabled = Boolean.parseBoolean(p.getProperty("enabled", "false"));
            enginePath = p.getProperty("path", "");
            try {
                engineDepth = Integer.parseInt(p.getProperty("depth", "6"));
            } catch (NumberFormatException e) {
                engineDepth = 6;
            }
        } catch (IOException ignored) {
        }
    }

    private static void save() {
        try {
            if (FILE.getParent() != null) Files.createDirectories(FILE.getParent());
            Properties p = new Properties();
            p.setProperty("enabled", String.valueOf(enabled));
            p.setProperty("path", enginePath == null ? "" : enginePath);
            p.setProperty("depth", String.valueOf(engineDepth));
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                p.store(w, "Xiangqi engine settings");
            }
        } catch (IOException ignored) {
        }
    }
}
