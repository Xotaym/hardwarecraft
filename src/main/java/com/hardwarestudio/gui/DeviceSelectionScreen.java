package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.arduino.ArduinoCli;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class DeviceSelectionScreen extends StudioScreen {
    private final ListView<ArduinoCli.Port> portList = new ListView<>();
    private final ListView<ArduinoCli.Board> boardList = new ListView<>();
    private String filterText = "";
    private Button refresh;
    private Button boardOptions;

    DeviceSelectionScreen(Studio studio, Screen parent) {
        super("hs.title.device", studio, parent);
    }

    @Override
    protected void init() {
        int left = (width - 24) * 2 / 5;
        int rightX = 16 + left;
        int right = width - rightX - 8;
        EditBox filter = new EditBox(font, rightX, 40, right, 18, Component.translatable("hs.device.filter"));
        filter.setMaxLength(200);
        filter.setHint(Component.translatable("hs.device.filter"));
        filter.setValue(filterText);
        addRenderableWidget(filter);
        portList.bounds(8, 62, left, height - 118);
        boardList.bounds(rightX, 62, right, height - 108);
        refresh = button("hs.button.refresh", 8, height - 28, 100, studio::refresh);
        Button useFqbn = button("hs.device.use_fqbn", rightX, height - 28, Math.min(140, right),
                () -> selectBoard(filterText.strip()));
        useFqbn.active = ArduinoCli.isFqbn(filterText.strip());
        filter.setResponder(value -> {
            filterText = value;
            useFqbn.active = ArduinoCli.isFqbn(value.strip());
        });
        button("hs.button.back", width - 68, 4, 60, this::onClose);
        boardOptions = button("hs.board_options.title", 8, height - 52, left,
                () -> open(new BoardOptionsScreen(studio, this)));
        boardOptions.active = ArduinoCli.isFqbn(studio.config.fqbn);
    }

    @Override
    public void tick() {
        refresh.active = !studio.refreshing();
        boardOptions.active = ArduinoCli.isFqbn(studio.config.fqbn);
    }

    private List<ListView.Row<ArduinoCli.Port>> portRows() {
        return studio.ports().stream().map(p -> new ListView.Row<>(p,
                p.address() + "  " + portLabel(p),
                p.address().equals(studio.config.port))).toList();
    }

    private static String portLabel(ArduinoCli.Port port) {
        String matches = port.matchingBoards().stream().map(ArduinoCli.Board::name)
                .filter(name -> !name.isBlank()).distinct().collect(Collectors.joining(", "));
        return matches.isEmpty() ? port.label() : matches;
    }

    private List<ListView.Row<ArduinoCli.Board>> boardRows() {
        String needle = filterText.strip().toLowerCase(Locale.ROOT);
        String currentBoard = ArduinoCli.boardId(studio.config.fqbn);
        return studio.boards().stream()
                .filter(b -> (b.name() + " " + b.fqbn()).toLowerCase(Locale.ROOT).contains(needle))
                .map(b -> new ListView.Row<>(b, b.name() + "  " + b.fqbn(), b.fqbn().equals(currentBoard)))
                .toList();
    }

    private void selectBoard(String fqbn) {
        studio.selectBoard(fqbn);
        show(Component.empty(), MUTED);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = (width - 24) * 2 / 5;
        int rightX = 16 + left;
        int right = width - rightX - 8;
        panel(graphics, 8, 62, left, height - 118);
        panel(graphics, rightX, 62, right, height - 108);
        text(graphics, Component.translatable("hs.device.ports"), 8, 46, left, MUTED);
        text(graphics, Component.translatable("hs.device.boards"), rightX, 28, right, MUTED);
        portList.render(graphics, font, portRows(), mouseX, mouseY);
        boardList.render(graphics, font, boardRows(), mouseX, mouseY);
        if (studio.ports().isEmpty()) {
            text(graphics, Component.translatable("hs.device.no_ports"), 12, 66, left - 8, WARN);
        }
        if (studio.boards().isEmpty()) {
            text(graphics, Component.translatable("hs.device.no_boards"), rightX + 4, 66, right - 8, WARN);
        }
        Component bottom = message.getString().isEmpty() ? Component.literal(studio.config.fqbn) : message;
        text(graphics, bottom, rightX, height - 41, right, message.getString().isEmpty() ? MUTED : messageColor);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && portList.click(mouseX, mouseY, port -> guarded(() -> {
            studio.selectPort(port.address());
            show(Component.empty(), MUTED);
        }))) {
            return true;
        }
        if (button == 0 && boardList.click(mouseX, mouseY, board -> {
            if (!board.fqbn().equals(ArduinoCli.boardId(studio.config.fqbn))) {
                guarded(() -> selectBoard(board.fqbn()));
            }
        })) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        return portList.scroll(mouseX, mouseY, scrollY) || boardList.scroll(mouseX, mouseY, scrollY)
                || super.scroll(mouseX, mouseY, scrollX, scrollY);
    }
}
