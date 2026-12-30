package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.tasks.BuildJob;
import com.hardwarestudio.tasks.SourceDiagnostic;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public final class ConsoleScreen extends StudioScreen {
    private static final int ROW = 10;

    private record Wrapped(String text, int color, SourceDiagnostic source) {
    }

    private final List<Wrapped> wrapped = new ArrayList<>();
    private BuildJob shown;
    private int shownVersion = -1;
    private int scrollBack;
    private List<Button> actions;
    private Button cancel;
    private Button copy;
    private int renderedStart;
    private int renderedCount;

    ConsoleScreen(Studio studio, Screen parent) {
        super("hs.title.console", studio, parent);
    }

    @Override
    protected void init() {
        int half = Math.min(130, (width - 20) / 2);
        actions = buildActions(height - 4, () -> build(() -> studio.build(false)), () -> build(studio::upload),
                () -> build(() -> studio.build(true)));
        cancel = button("hs.button.cancel", 8, toolsY(), half, () -> studio.job().cancel());
        copy = button("hs.button.copy", 12 + half, toolsY(), half,
                () -> minecraft.keyboardHandler.setClipboard(studio.job().lines().stream()
                        .map(BuildJob.Line::text).collect(Collectors.joining("\n"))));
        button("hs.button.back", width - 68, 4, 60, this::onClose);
        shownVersion = -1;
        updateButtons();
    }

    private void build(Runnable action) {
        show(Component.empty(), MUTED);
        action.run();
        scrollBack = 0;
        updateButtons();
    }

    @Override
    public void tick() {
        updateButtons();
    }

    private void updateButtons() {
        BuildJob job = studio.job();
        boolean running = job != null && job.running();
        actions.forEach(button -> button.active = !running);
        cancel.active = running;
        copy.active = job != null;
    }

    private int visibleRows() {
        return Math.max(1, (toolsY() - 61) / ROW);
    }

    private int toolsY() {
        return height - buildActionsHeight() - 24;
    }

    private void wrap(BuildJob job) {
        if (job == shown && job.version() == shownVersion) {
            return;
        }
        shown = job;
        shownVersion = job.version();
        wrapped.clear();
        int max = width - 24;
        for (BuildJob.Line line : job.lines()) {
            String rest = line.text();
            int color = rest.contains("error:") || rest.startsWith("Error") ? BAD
                    : rest.contains("warning:") ? WARN : line.error() ? 0xFFD9A0A0 : TEXT;
            do {
                String part = font.plainSubstrByWidth(rest, max);
                if (part.isEmpty()) {
                    part = rest;
                }
                wrapped.add(new Wrapped(part, line.source() == null ? color : BAD, line.source()));
                rest = rest.substring(part.length());
            } while (!rest.isEmpty());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int outputBottom = Math.max(44, toolsY() - 23);
        panel(graphics, 8, 34, width - 16, outputBottom - 34);
        BuildJob job = studio.job();
        if (job == null) {
            text(graphics, Component.translatable("hs.console.idle"), 12, 38, width - 24, MUTED);
            text(graphics, message, 8, 22, width - 16, messageColor);
            return;
        }
        wrap(job);
        int rows = visibleRows();
        scrollBack = Math.max(0, Math.min(scrollBack, wrapped.size() - rows));
        int start = Math.max(0, wrapped.size() - rows - scrollBack);
        renderedStart = start;
        renderedCount = Math.min(wrapped.size() - start, rows);
        boolean canNavigate = studio.matchesCurrentProject(job);
        SourceDiagnostic hovered = null;
        for (int i = start; i < start + renderedCount; i++) {
            Wrapped row = wrapped.get(i);
            int y = 37 + (i - start) * ROW;
            if (canNavigate && row.source() != null) {
                boolean hover = mouseX >= 8 && mouseX < width - 8 && mouseY >= y && mouseY < y + ROW;
                graphics.fill(9, y - 1, width - 9, y + ROW - 1, hover ? 0xFF632B39 : 0xFF3B2029);
                if (hover) {
                    hovered = row.source();
                }
            }
            graphics.drawString(font, row.text(), 12, y, row.color(), false);
        }
        BuildJob.State state = job.state();
        Component status = state == BuildJob.State.FAILED && job.failure() != null ? describe(job.failure())
                : state == BuildJob.State.FAILED ? Component.translatable("hs.status.failed", job.exitCode())
                : Component.translatable("hs.status." + state.name().toLowerCase(java.util.Locale.ROOT));
        int color = state == BuildJob.State.FAILED ? BAD : job.running() ? WARN
                : state == BuildJob.State.CANCELLED ? MUTED : GOOD;
        if (message.getString().isEmpty()) {
            text(graphics, status, 8, 22, width - 16, color);
        } else {
            text(graphics, message, 8, 22, width - 16, messageColor);
        }
        Path log = job.logFile();
        Path output = job.outputDirectory();
        if (output != null) {
            text(graphics, Component.translatable("hs.status.output", output.toString()),
                    8, toolsY() - 20, width - 16, MUTED);
        }
        if (log != null) {
            text(graphics, Component.translatable("hs.status.log", log.toString()),
                    8, toolsY() - 10, width - 16, MUTED);
        }
        if (hovered != null) {
            String file = hovered.file().isEmpty() ? studio.config.draftName + ".ino" : hovered.file();
            graphics.renderTooltip(font, Component.translatable("hs.console.jump", file, hovered.line()), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= 8 && mouseX < width - 8 && mouseY >= 37 && shown == studio.job()
                && shown != null && studio.matchesCurrentProject(shown)) {
            int row = (int) (mouseY - 37) / ROW;
            if (row < renderedCount) {
                SourceDiagnostic target = wrapped.get(renderedStart + row).source();
                if (target != null) {
                    guarded(() -> {
                        SketchEditorScreen editor = getEditor();
                        editor.reveal(target);
                        open(editor);
                    });
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private SketchEditorScreen getEditor() {
        Screen parent = parentScreen();
        return parent instanceof SketchEditorScreen editor ? editor : new SketchEditorScreen(studio, this);
    }

    @Override
    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollBack += (int) Math.signum(scrollY) * 3;
        return true;
    }
}
