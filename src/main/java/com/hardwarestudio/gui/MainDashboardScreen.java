package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.arduino.ArduinoCli;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class MainDashboardScreen extends StudioScreen {
    private Button refresh;

    public MainDashboardScreen(Studio studio) {
        super("hs.title.dashboard", studio, null);
    }

    @Override
    protected void init() {
        int w = Math.min(300, width - 20);
        int x = (width - w) / 2;
        int half = (w - 4) / 2;
        int y = 118;
        button("hs.button.editor", x, y, half, () -> open(new SketchEditorScreen(studio, this)));
        button("hs.button.device", x + half + 4, y, half, () -> open(new DeviceSelectionScreen(studio, this)));
        button("hs.button.console", x, y + 24, half, () -> open(new ConsoleScreen(studio, this)));
        button("hs.button.settings", x + half + 4, y + 24, half, () -> open(new SettingsScreen(studio, this)));
        button("hs.button.serial", x, y + 48, half, () -> open(new SerialMonitorScreen(studio, this)));
        refresh = button("hs.button.refresh", x + half + 4, y + 48, half, studio::refresh);
    }

    @Override
    public void tick() {
        refresh.active = !studio.refreshing();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int w = Math.min(300, width - 20);
        int x = (width - w) / 2;
        panel(graphics, x, 30, w, 78);

        boolean cliOk = !studio.cliVersion().isEmpty();
        Component cli = studio.refreshing() ? Component.translatable("hs.value.checking")
                : cliOk ? Component.literal(studio.cliVersion()) : Component.translatable("hs.value.missing");
        text(graphics, Component.translatable("hs.dashboard.cli", cli), x + 6, 36, w - 12,
                studio.refreshing() ? MUTED : cliOk ? GOOD : BAD);

        String fqbn = studio.config.fqbn;
        String boardId = ArduinoCli.boardId(fqbn);
        Component board = fqbn.isEmpty() ? Component.translatable("hs.value.none")
                : Component.literal(studio.boards().stream().filter(b -> b.fqbn().equals(boardId))
                .map(ArduinoCli.Board::name).findFirst().orElse(fqbn));
        text(graphics, Component.translatable("hs.dashboard.board", board), x + 6, 50, w - 12, TEXT);

        boolean connected = studio.portConnected();
        Component port = studio.config.port.isEmpty() ? Component.translatable("hs.value.none")
                : connected ? Component.literal(studio.config.port)
                : Component.translatable("hs.value.disconnected", studio.config.port);
        text(graphics, Component.translatable("hs.dashboard.port", port), x + 6, 64, w - 12, TEXT);

        boolean installed = studio.boards().stream().anyMatch(b -> b.fqbn().equals(boardId));
        String reason = !cliOk ? "hs.reason.cli" : !ArduinoCli.isFqbn(fqbn) ? "hs.reason.board"
                : !installed ? "hs.reason.board_unavailable"
                : !connected ? "hs.reason.port" : null;
        Component status = studio.refreshing() ? Component.translatable("hs.value.checking")
                : reason == null ? Component.translatable("hs.dashboard.ready")
                : Component.translatable("hs.dashboard.not_ready", Component.translatable(reason));
        text(graphics, status, x + 6, 84, w - 12, studio.refreshing() ? MUTED : reason == null ? GOOD : WARN);
        if (!studio.refreshing() && studio.cliError() != null) {
            text(graphics, describe(studio.cliError()), x + 6, 96, w - 12, BAD);
        }
    }
}
