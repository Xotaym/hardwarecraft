package com.hardwarestudio.gui;

import com.hardwarestudio.editor.Highlighter;
import com.hardwarestudio.editor.TextDocument;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

final class CodeEditor {
    private static final int CELL = 6;
    private static final int ROW = 10;
    private static final int GUTTER = 30;

    private final TextDocument document;
    private final List<int[]> highlighted = new ArrayList<>();
    private int highlightedRevision = -1;
    private boolean inComment;
    private int x;
    private int y;
    private int width;
    private int height;
    private int top;
    private int left;

    CodeEditor(TextDocument document) {
        this.document = document;
    }

    TextDocument document() {
        return document;
    }

    void bounds(int newX, int newY, int newWidth, int newHeight) {
        x = newX;
        y = newY;
        width = newWidth;
        height = newHeight;
        follow();
    }

    private int rows() {
        return Math.max(1, (height - 4) / ROW);
    }

    private int columns() {
        return Math.max(1, (width - GUTTER - 6) / CELL);
    }

    void follow() {
        int line = document.cursorLine();
        int column = document.cursorColumn();
        top = Math.max(Math.min(top, line), line - rows() + 1);
        left = Math.max(Math.min(left, column), column - columns() + 1);
    }

    void render(GuiGraphics graphics, Font font) {
        graphics.enableScissor(x, y, x + width, y + height);
        try {
            EditorRendering.draw(graphics, () -> draw(graphics, font));
        } finally {
            graphics.disableScissor();
        }
    }

    private void draw(GuiGraphics graphics, Font font) {
        int textX = x + GUTTER + 4;
        int[] selection = document.selection();
        int last = Math.min(document.lineCount(), top + rows());
        highlightThrough(last);
        for (int i = top; i < last; i++) {
            String line = document.line(i);
            int[] colors = highlighted.get(i);
            int rowY = y + 2 + (i - top) * ROW;
            String number = Integer.toString(i + 1);
            graphics.drawString(font, number, x + GUTTER - 2 - font.width(number), rowY + 1,
                    StudioScreen.MUTED, false);
            if (document.hasSelection() && i >= selection[0] && i <= selection[2]) {
                int from = i == selection[0] ? selection[1] : 0;
                int to = i == selection[2] ? selection[3] : line.length() + 1;
                int startX = textX + Math.max(0, from - left) * CELL;
                int endX = textX + Math.max(0, to - left) * CELL;
                graphics.fill(startX, rowY, Math.min(endX, x + width), rowY + ROW, StudioScreen.ACCENT);
            }
            for (int column = left; column < Math.min(line.length(), left + columns()); column++) {
                char character = line.charAt(column);
                if (character != ' ' && character != '\t' && character != '\uFEFF') {
                    String glyph = String.valueOf(character);
                    int offset = (CELL - font.width(glyph)) / 2;
                    graphics.drawString(font, glyph, textX + (column - left) * CELL + offset, rowY + 1,
                            colors[column], false);
                }
            }
            if (i == document.cursorLine() && (System.currentTimeMillis() / 500) % 2 == 0
                    && document.cursorColumn() >= left) {
                int cursorX = textX + (document.cursorColumn() - left) * CELL;
                graphics.fill(cursorX, rowY, cursorX + 1, rowY + ROW, StudioScreen.TEXT);
            }
        }
    }

    private void highlightThrough(int end) {
        if (highlightedRevision != document.revision()) {
            highlighted.clear();
            highlightedRevision = document.revision();
            inComment = false;
        }
        for (int i = highlighted.size(); i < end; i++) {
            String line = document.line(i);
            int[] colors = new int[line.length()];
            inComment = Highlighter.highlight(line, inComment, colors);
            highlighted.add(colors);
        }
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    void point(double mouseX, double mouseY, boolean select) {
        int line = top + (int) Math.floor((mouseY - y - 2) / ROW);
        int column = left + (int) Math.round((mouseX - x - GUTTER - 4) / CELL);
        document.moveTo(line, column, select);
        follow();
    }

    void scroll(double amount) {
        int step = (int) Math.signum(amount) * 3;
        if (Screen.hasShiftDown()) {
            left = Math.max(0, left - step * 2);
        } else {
            top = Math.max(0, Math.min(top - step, document.lineCount() - 1));
        }
    }

    boolean type(char character) {
        if (character < ' ' || character == 127) {
            return false;
        }
        document.insert(String.valueOf(character));
        follow();
        return true;
    }

    boolean key(int key) {
        boolean shift = Screen.hasShiftDown();
        if (Screen.isSelectAll(key)) {
            document.selectAll();
        } else if (Screen.isCopy(key) || Screen.isCut(key)) {
            if (document.hasSelection()) {
                Minecraft.getInstance().keyboardHandler.setClipboard(document.selectedText());
                if (Screen.isCut(key)) {
                    document.eraseSelection();
                }
            }
        } else if (Screen.isPaste(key)) {
            document.insert(Minecraft.getInstance().keyboardHandler.getClipboard());
        } else if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_Z) {
            document.undo();
        } else {
            switch (key) {
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> document.newLine();
                case GLFW.GLFW_KEY_TAB -> document.indent();
                case GLFW.GLFW_KEY_BACKSPACE -> document.backspace();
                case GLFW.GLFW_KEY_DELETE -> document.delete();
                case GLFW.GLFW_KEY_LEFT -> document.left(shift);
                case GLFW.GLFW_KEY_RIGHT -> document.right(shift);
                case GLFW.GLFW_KEY_UP -> document.moveTo(document.cursorLine() - 1, document.cursorColumn(), shift);
                case GLFW.GLFW_KEY_DOWN -> document.moveTo(document.cursorLine() + 1, document.cursorColumn(), shift);
                case GLFW.GLFW_KEY_PAGE_UP -> document.moveTo(document.cursorLine() - rows(), document.cursorColumn(), shift);
                case GLFW.GLFW_KEY_PAGE_DOWN -> document.moveTo(document.cursorLine() + rows(), document.cursorColumn(), shift);
                case GLFW.GLFW_KEY_HOME -> document.home(shift);
                case GLFW.GLFW_KEY_END -> document.end(shift);
                default -> {
                    return false;
                }
            }
        }
        follow();
        return true;
    }
}
