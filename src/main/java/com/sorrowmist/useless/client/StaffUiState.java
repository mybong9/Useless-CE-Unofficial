package com.sorrowmist.useless.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sorrowmist.useless.UselessMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.client.Minecraft;

final class StaffUiState {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static StaffUiState instance;
    boolean aeStyle;
    boolean sidebarCollapsed;
    String activeTab = "MAIN";
    Window staff = new Window(440, 280);
    Window tools = new Window(480, 320);
    java.util.List<String> toolGroups;
    String toolLayout;

    static StaffUiState get() {
        if (instance != null) return instance;
        Path path = path();
        if (Files.isRegularFile(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                instance = GSON.fromJson(reader, StaffUiState.class);
            } catch (IOException | RuntimeException error) {
                UselessMod.LOG.warn("Could not load staff window preferences", error);
            }
        }
        if (instance == null) instance = new StaffUiState();
        if (instance.staff == null) instance.staff = new Window(440, 280);
        if (instance.tools == null) instance.tools = new Window(480, 320);
        return instance;
    }

    void save() {
        Path path = path();
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            try (Writer out = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                GSON.toJson(this, out);
            }
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
            UselessMod.LOG.warn("Could not save staff window preferences", error);
        }
    }

    private static Path path() {
        return Minecraft.getMinecraft().gameDir.toPath().resolve("config/useless_stretcher-windows.json");
    }

    static final class Window {
        int width;
        int height;
        double x = 0.5;
        double y = 0.5;

        Window(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }
}
