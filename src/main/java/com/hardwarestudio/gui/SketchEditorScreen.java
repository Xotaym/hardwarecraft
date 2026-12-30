package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.editor.SketchStore;
import com.hardwarestudio.tasks.SourceDiagnostic;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SketchEditorScreen extends StudioScreen {
    private final Map<String, CodeEditor> tabs = new LinkedHashMap<>();
    private CodeEditor editor;
    private String activeFile = "";
    private int projectVersion = -1;
    private EditBox name;
    private String pending = "";

    SketchEditorScreen(Studio studio, Screen parent) {
        super("hs.title.editor", studio, parent);
        syncProject();
    }

    @Override
    protected void init() {
        syncProject();
        int buttonWidth = Math.min(70, (width - 16 - 110) / 4 - 4);
        name = new EditBox(font, 8, 22, 106, 18, Component.translatable("hs.editor.name"));
        name.setMaxLength(63);
        name.setValue(studio.config.draftName);
        name.setResponder(value -> {
            studio.config.draftName = value;
            clearConfirmation();
        });
        addRenderableWidget(name);
        int x = 118;
        button("hs.button.save", x, 21, buttonWidth, this::save);
        button("hs.button.open", x + (buttonWidth + 4), 21, buttonWidth,
                () -> discarding("open", () -> open(new OpenSketchScreen(studio, this))));
        button("hs.button.new", x + (buttonWidth + 4) * 2, 21, buttonWidth, () -> discarding("new", () -> {
            studio.newSketch();
            rebuildWidgets();
        }));
        button("hs.button.clear", x + (buttonWidth + 4) * 3, 21, buttonWidth, () -> {
            clearConfirmation();
            studio.document.clear();
            editor.follow();
        });
        buildActions(height - 4, () -> build(() -> studio.build(false)), () -> build(studio::upload),
                () -> build(() -> studio.build(true)));
        button("hs.button.back", width - 68, 2, 60, this::onClose);
        initTabs();
        editor.bounds(8, 66, width - 16, contentBottom() - 66);
    }

    private void syncProject() {
        if (studio.projectVersion() != projectVersion) {
            projectVersion = studio.projectVersion();
            tabs.clear();
            activeFile = "";
            editor = new CodeEditor(studio.document);
            tabs.put(activeFile, editor);
        }
    }

    private void initTabs() {
        int pickerWidth = Math.max(60, font.width(Component.translatable("hs.project.files")) + 12);
        int capacity = Math.max(1, (width - pickerWidth - 20) / 75);
        List<String> visible = new ArrayList<>(tabs.keySet());
        int activeIndex = visible.indexOf(activeFile);
        if (activeIndex >= capacity) {
            visible.remove(activeIndex);
            visible.add(capacity - 1, activeFile);
        }
        int total = Math.min(capacity, visible.size());
        int tabWidth = Math.min(115, (width - pickerWidth - 20) / total - 4);
        for (int i = 0; i < total; i++) {
            String file = visible.get(i);
            String label = file.isEmpty() ? studio.config.draftName + ".ino" : file.substring(file.lastIndexOf('/') + 1);
            Button tab = Button.builder(Component.literal(font.plainSubstrByWidth(label, tabWidth - 6)),
                            widget -> guarded(() -> selectFile(file)))
                    .bounds(8 + i * (tabWidth + 4), 43, tabWidth, 20)
                    .tooltip(Tooltip.create(Component.literal(file.isEmpty() ? label : file))).build();
            tab.active = !file.equals(activeFile);
            addRenderableWidget(tab);
        }
        button("hs.project.files", width - pickerWidth - 8, 43, pickerWidth,
                () -> open(new ProjectFilesScreen(studio, this)));
    }

    void selectFile(String file) {
        syncProject();
        editor = tabs.computeIfAbsent(file, key -> new CodeEditor(studio.projectFile(key)));
        activeFile = file;
        if (minecraft != null && minecraft.screen == this) {
            rebuildWidgets();
        }
    }

    String activeFile() {
        return activeFile;
    }

    void reveal(SourceDiagnostic diagnostic) {
        selectFile(diagnostic.file());
        editor.document().moveTo(diagnostic.line() - 1, diagnostic.column() - 1, false);
        editor.follow();
    }

    private void save() {
        if (studio.wouldOverwrite() && !pending.equals("save")) {
            pending = "save";
            show(Component.translatable("hs.editor.confirm_overwrite"), WARN);
            return;
        }
        pending = "";
        Path file = studio.save();
        show(Component.translatable("hs.editor.saved", file.toString()), GOOD);
    }

    private void discarding(String action, Runnable task) {
        if (studio.dirty() && !pending.equals(action)) {
            pending = action;
            show(Component.translatable("hs.editor.confirm_discard"), WARN);
            return;
        }
        pending = "";
        show(Component.empty(), MUTED);
        task.run();
    }

    private void build(Runnable action) {
        action.run();
        open(new ConsoleScreen(studio, this));
    }

    private int contentBottom() {
        return height - buildActionsHeight() - 40;
    }

    private boolean typingName() {
        return getFocused() == name;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int contentBottom = contentBottom();
        panel(graphics, 8, 66, width - 16, contentBottom - 66);
        editor.render(graphics, font);
        Component position = Component.translatable("hs.editor.position",
                editor.document().cursorLine() + 1, editor.document().cursorColumn() + 1);
        if (studio.dirty()) {
            position = position.copy().append(" • ").append(Component.translatable("hs.editor.modified"));
        }
        text(graphics, position, 8, contentBottom + 3, width - 16, MUTED);
        var messageLines = font.split(message, width - 16);
        for (int i = 0; i < Math.min(messageLines.size(), 2); i++) {
            graphics.drawString(font, messageLines.get(i), 8, contentBottom + 15 + i * 10, messageColor, false);
        }
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key != GLFW.GLFW_KEY_ESCAPE) {
            if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_S) {
                guarded(this::save);
                return true;
            }
            if (!typingName() && editor.key(key)) {
                clearConfirmation();
                setFocused(null);
                return true;
            }
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (typingName()) {
            return super.charTyped(character, modifiers);
        }
        clearConfirmation();
        return editor.type(character);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && editor.contains(mouseX, mouseY)) {
            setFocused(null);
            editor.point(mouseX, mouseY, Screen.hasShiftDown());
            setDragging(true);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && getFocused() == null && isDragging()) {
            editor.point(mouseX, mouseY, true);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        editor.scroll(scrollY);
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        files.stream()
                .filter(SketchStore::isIno)
                .findFirst()
                .ifPresent(file -> guarded(() -> discarding("drop:" + file, () -> {
                    studio.importFile(file);
                    rebuildWidgets();
                })));
    }

    private void clearConfirmation() {
        if (!pending.isEmpty()) {
            pending = "";
            show(Component.empty(), MUTED);
        }
    }

    @Override
    public void removed() {
        studio.persist();
    }
}
