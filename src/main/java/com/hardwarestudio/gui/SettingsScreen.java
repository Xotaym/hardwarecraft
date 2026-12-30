package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.serial.SerialMonitor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class SettingsScreen extends StudioScreen {
    private EditBox cli;
    private EditBox sketches;
    private EditBox baud;

    SettingsScreen(Studio studio, Screen parent) {
        super("hs.title.settings", studio, parent);
    }

    private EditBox field(String key, int y, String value) {
        EditBox box = new EditBox(font, 8, y, width - 16, 18, Component.translatable(key));
        box.setMaxLength(1024);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    @Override
    protected void init() {
        cli = field("hs.settings.cli", 42, cli == null ? studio.config.cliPath : cli.getValue());
        sketches = field("hs.settings.sketches", 80, sketches == null ? studio.config.sketchDir : sketches.getValue());
        baud = field("hs.settings.baud", 118, baud == null ? Integer.toString(studio.config.serialBaud) : baud.getValue());
        baud.setMaxLength(8);
        baud.setFilter(value -> value.chars().allMatch(ch -> ch >= '0' && ch <= '9'));
        addRenderableWidget(Button.builder(serialAutoLabel(), widget -> guarded(() -> {
                    studio.config.serialAutoOpen = !studio.config.serialAutoOpen;
                    widget.setMessage(serialAutoLabel());
                    studio.persist();
                })).bounds(8, 141, width - 16, 20).build());
        button("hs.button.apply", 8, 166, 160, () -> {
            String directory = sketches.getValue().trim();
            studio.sketchRoot(directory);
            int speed = SerialMonitor.parseBaud(baud.getValue());
            studio.setSerialBaud(speed);
            show(Component.empty(), MUTED);
            studio.config.cliPath = cli.getValue().trim();
            studio.config.sketchDir = directory;
            studio.persist();
            studio.refresh();
        });
        button("hs.button.back", width - 68, 4, 60, this::onClose);
    }

    private Component serialAutoLabel() {
        return CommonComponents.optionNameValue(Component.translatable("hs.settings.serial_auto"),
                studio.config.serialAutoOpen ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        text(graphics, Component.translatable("hs.settings.cli"), 8, 30, width - 16, MUTED);
        text(graphics, Component.translatable("hs.settings.sketches"), 8, 68, width - 16, MUTED);
        text(graphics, Component.translatable("hs.settings.baud"), 8, 106, width - 16, MUTED);
        if (!message.getString().isEmpty()) {
            text(graphics, message, 8, 194, width - 16, messageColor);
        } else if (studio.refreshing()) {
            text(graphics, Component.translatable("hs.value.checking"), 8, 194, width - 16, MUTED);
        } else if (studio.cliError() != null) {
            text(graphics, describe(studio.cliError()), 8, 194, width - 16, BAD);
            if (studio.cliVersion().isEmpty()) {
                text(graphics, Component.translatable("hs.settings.install"), 8, 208, width - 16, MUTED);
            }
        } else if (!studio.cliVersion().isEmpty()) {
            text(graphics, Component.translatable("hs.dashboard.cli", studio.cliVersion()), 8, 194, width - 16, GOOD);
        }
    }
}
