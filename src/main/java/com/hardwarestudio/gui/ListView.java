package com.hardwarestudio.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

final class ListView<T> {
    private static final int ROW = 12;

    record Row<T>(T value, String label, boolean selected) {
    }

    private int x;
    private int y;
    private int width;
    private int height;
    private int scroll;
    private List<Row<T>> rows = List.of();

    void bounds(int newX, int newY, int newWidth, int newHeight) {
        x = newX;
        y = newY;
        width = newWidth;
        height = newHeight;
    }

    void render(GuiGraphics graphics, Font font, List<Row<T>> current, int mouseX, int mouseY) {
        rows = current;
        clamp();
        String tooltip = null;
        for (int i = 0; i < height / ROW && i + scroll < rows.size(); i++) {
            Row<T> row = rows.get(i + scroll);
            int top = y + i * ROW;
            boolean hovered = contains(mouseX, mouseY) && (mouseY - y) / ROW == i;
            if (row.selected()) {
                graphics.fill(x, top, x + width, top + ROW, StudioScreen.ACCENT);
            } else if (hovered) {
                graphics.fill(x, top, x + width, top + ROW, StudioScreen.BORDER);
            }
            String label = font.plainSubstrByWidth(row.label(), width - 6);
            graphics.drawString(font, label, x + 3, top + 2, StudioScreen.TEXT, false);
            if (hovered && !label.equals(row.label())) {
                tooltip = row.label();
            }
        }
        if (tooltip != null) {
            graphics.renderTooltip(font, Component.literal(tooltip), mouseX, mouseY);
        }
    }

    boolean click(double mouseX, double mouseY, Consumer<T> action) {
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        int index = (int) (mouseY - y) / ROW;
        if (index >= height / ROW || index + scroll >= rows.size()) {
            return false;
        }
        action.accept(rows.get(index + scroll).value());
        return true;
    }

    boolean scroll(double mouseX, double mouseY, double amount) {
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        scroll -= (int) Math.signum(amount) * 3;
        clamp();
        return true;
    }

    private void clamp() {
        scroll = Math.max(0, Math.min(scroll, rows.size() - height / ROW));
    }

    void resetScroll() {
        scroll = 0;
        rows = List.of();
    }

    private boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
