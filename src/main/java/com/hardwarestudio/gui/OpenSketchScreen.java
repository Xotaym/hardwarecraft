package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.editor.SketchStore;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;

public final class OpenSketchScreen extends StudioScreen {
    private final ListView<String> list = new ListView<>();
    private List<String> names = List.of();

    OpenSketchScreen(Studio studio, Screen parent) {
        super("hs.title.open", studio, parent);
    }

    @Override
    protected void init() {
        list.bounds(8, 28, width - 16, height - 58);
        button("hs.button.back", width - 68, 4, 60, this::onClose);
        guarded(() -> names = SketchStore.list(studio.sketchRoot()));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        panel(graphics, 8, 28, width - 16, height - 58);
        list.render(graphics, font, names.stream()
                .map(n -> new ListView.Row<>(n, n, n.equals(studio.config.draftName))).toList(), mouseX, mouseY);
        if (names.isEmpty()) {
            text(graphics, Component.translatable("hs.open.empty", studio.config.sketchDir), 12, 32, width - 24, MUTED);
        }
        text(graphics, Component.translatable("hs.open.drop"), 8, height - 24, width - 16, MUTED);
        text(graphics, message, 8, height - 12, width - 16, messageColor);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && list.click(mouseX, mouseY, selected -> guarded(() -> {
            studio.open(selected);
            onClose();
        }))) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        return list.scroll(mouseX, mouseY, scrollY);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        files.stream().filter(SketchStore::isIno).findFirst().ifPresent(file -> guarded(() -> {
            studio.importFile(file);
            onClose();
        }));
    }
}
