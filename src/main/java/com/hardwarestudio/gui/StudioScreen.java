package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.arduino.StudioException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

abstract class StudioScreen extends ScrollScreen {
    static final int PANEL = 0xD0101418;
    static final int BORDER = 0xFF2A3540;
    static final int TEXT = 0xFFE0E0E0;
    static final int MUTED = 0xFF8A96A3;
    static final int GOOD = 0xFF6FCF6F;
    static final int BAD = 0xFFFF6B6B;
    static final int WARN = 0xFFF2C14E;
    static final int ACCENT = 0xFF2D5F8B;

    protected final Studio studio;
    private final Screen parent;
    protected Component message = Component.empty();
    protected int messageColor = MUTED;

    StudioScreen(String titleKey, Studio studio, Screen parent) {
        super(Component.translatable(titleKey));
        this.studio = studio;
        this.parent = parent;
    }

    protected Button button(String key, int x, int y, int width, Runnable action) {
        return addRenderableWidget(Button.builder(Component.translatable(key), b -> guarded(action))
                .bounds(x, y, width, 20).build());
    }

    private int buttonWidth(String key) {
        return font.width(Component.translatable(key)) + 14;
    }

    protected int buildActionsHeight() {
        int required = buttonWidth("hs.button.compile") + buttonWidth("hs.button.upload")
                + buttonWidth("hs.button.compile_upload") + 24;
        return required <= width ? 24 : 48;
    }

    protected List<Button> buildActions(int bottom, Runnable compile, Runnable upload, Runnable compileUpload) {
        int compileWidth = buttonWidth("hs.button.compile");
        int uploadWidth = buttonWidth("hs.button.upload");
        int combinedWidth = Math.min(width - 16, buttonWidth("hs.button.compile_upload"));
        int rowHeight = buildActionsHeight();
        int firstY = bottom - rowHeight + 4;
        if (rowHeight > 24) {
            int half = (width - 20) / 2;
            compileWidth = Math.min(compileWidth, half);
            uploadWidth = Math.min(uploadWidth, half);
        }
        int combinedX = rowHeight == 24 ? 16 + compileWidth + uploadWidth : 8;
        return List.of(button("hs.button.compile", 8, firstY, compileWidth, compile),
                button("hs.button.upload", 12 + compileWidth, firstY, uploadWidth, upload),
                button("hs.button.compile_upload", combinedX, bottom - 20, combinedWidth, compileUpload));
    }

    protected void guarded(Runnable action) {
        try {
            action.run();
        } catch (StudioException e) {
            show(describe(e), BAD);
        }
    }

    protected void show(Component text, int color) {
        message = text;
        messageColor = color;
    }

    static Component describe(StudioException e) {
        return Component.translatable(e.key(), e.args());
    }

    protected void open(Screen screen) {
        minecraft.setScreen(screen);
    }

    protected Screen parentScreen() {
        return parent;
    }

    protected void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, BORDER);
        graphics.fill(x, y, x + width, y + height, PANEL);
    }

    protected void text(GuiGraphics graphics, Component value, int x, int y, int maxWidth, int color) {
        graphics.drawString(font, font.plainSubstrByWidth(value.getString(), maxWidth), x, y, color, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, 8, 8, TEXT);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
