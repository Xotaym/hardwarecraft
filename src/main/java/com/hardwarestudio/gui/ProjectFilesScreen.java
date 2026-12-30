package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

final class ProjectFilesScreen extends StudioScreen {
    private final SketchEditorScreen editor;
    private final ListView<String> files = new ListView<>();
    private List<String> names = List.of();
    private EditBox newFile;

    ProjectFilesScreen(Studio studio, SketchEditorScreen editor) {
        super("hs.project.files", studio, editor);
        this.editor = editor;
    }

    @Override
    protected void init() {
        files.bounds(8, 28, width - 16, height - 79);
        guarded(() -> names = studio.projectFiles());
        String oldValue = newFile == null ? "" : newFile.getValue();
        newFile = new EditBox(font, 8, height - 24, width - 108, 18, Component.translatable("hs.project.new_file_hint"));
        newFile.setMaxLength(240);
        newFile.setHint(Component.translatable("hs.project.new_file_hint"));
        newFile.setValue(oldValue);
        addRenderableWidget(newFile);
        button("hs.project.new_file", width - 94, height - 25, 86, () -> {
            String name = newFile.getValue().strip().replace('\\', '/');
            studio.createProjectFile(name);
            select(name);
        });
        button("hs.button.back", width - 68, 4, 60, this::onClose);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        panel(graphics, 8, 28, width - 16, height - 79);
        List<ListView.Row<String>> rows = new ArrayList<>();
        rows.add(new ListView.Row<>("", studio.config.draftName + ".ino", editor.activeFile().isEmpty()));
        for (String file : names) {
            rows.add(new ListView.Row<>(file, file, file.equals(editor.activeFile())));
        }
        files.render(graphics, font, rows, mouseX, mouseY);
        text(graphics, message, 8, height - 44, width - 16, messageColor);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return button == 0 && files.click(mouseX, mouseY, file -> guarded(() -> select(file)))
                || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        return files.scroll(mouseX, mouseY, scrollY) || super.scroll(mouseX, mouseY, scrollX, scrollY);
    }

    private void select(String file) {
        editor.selectFile(file);
        onClose();
    }
}
