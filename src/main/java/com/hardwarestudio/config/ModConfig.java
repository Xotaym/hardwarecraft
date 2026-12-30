package com.hardwarestudio.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.hardwarestudio.editor.SketchStore;
import com.hardwarestudio.editor.ProjectDrafts;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class ModConfig {
    public static final int DEFAULT_SERIAL_BAUD = 115200;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String cliPath = "arduino-cli";
    public String sketchDir = "";
    public String fqbn = "";
    public String port = "";
    public int serialBaud = DEFAULT_SERIAL_BAUD;
    public boolean serialAutoOpen = true;
    public boolean serialCrLf;
    public String draftName = "sketch";
    public String draftText;
    public String draftSource = "";
    public boolean draftDirty = false;
    public String savedDraftName;
    public String savedDraftText;
    public Map<String, ProjectDrafts.SavedFile> draftFiles = Map.of();

    public static ModConfig load(Path file, Path defaultSketchDir) {
        ModConfig config = null;
        if (Files.isRegularFile(file)) {
            try {
                config = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), ModConfig.class);
            } catch (IOException | RuntimeException ignored) {
                config = null;
            }
        }
        if (config == null) {
            config = new ModConfig();
        }
        if (config.sketchDir == null || config.sketchDir.isBlank()) {
            config.sketchDir = defaultSketchDir.toString();
        }
        if (config.cliPath == null) {
            config.cliPath = "arduino-cli";
        }
        if (config.fqbn == null) {
            config.fqbn = "";
        }
        if (config.port == null) {
            config.port = "";
        }
        if (config.serialBaud <= 0) {
            config.serialBaud = DEFAULT_SERIAL_BAUD;
        }
        if (config.draftName == null) {
            config.draftName = "sketch";
        }
        if (config.draftSource == null) {
            config.draftSource = "";
        }
        return config;
    }

    public void save(Path file) throws IOException {
        SketchStore.writeAtomically(file, GSON.toJson(this));
    }
}
