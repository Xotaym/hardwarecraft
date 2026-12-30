package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.arduino.ArduinoCli;
import com.hardwarestudio.arduino.StudioException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

final class BoardOptionsScreen extends StudioScreen {
    private final String board;
    private final ListView<ArduinoCli.BoardOption> categories = new ListView<>();
    private final ListView<ArduinoCli.OptionValue> choices = new ListView<>();
    private final Map<String, String> overrides = new LinkedHashMap<>();
    private CompletableFuture<List<ArduinoCli.BoardOption>> loading;
    private List<ArduinoCli.BoardOption> options = List.of();
    private ArduinoCli.BoardOption selected;
    private Button apply;
    private Button defaults;

    BoardOptionsScreen(Studio studio, Screen parent) {
        super("hs.board_options.title", studio, parent);
        String fqbn = studio.config.fqbn;
        board = ArduinoCli.boardId(fqbn);
        if (fqbn.length() > board.length()) {
            for (String option : fqbn.substring(board.length() + 1).split(",")) {
                String[] pair = option.split("=", 2);
                if (pair.length == 2) {
                    overrides.put(pair[0], pair[1]);
                }
            }
        }
        loading = studio.boardOptions(board);
    }

    @Override
    protected void init() {
        int left = (width - 24) / 2;
        categories.bounds(8, 48, left, height - 96);
        choices.bounds(16 + left, 48, width - 24 - left, height - 96);
        apply = button("hs.board_options.apply", 8, height - 25, Math.min(140, left), this::apply);
        defaults = button("hs.board_options.defaults", 16 + left, height - 25, Math.min(140, width - 24 - left), overrides::clear);
        button("hs.button.back", width - 68, 4, 60, this::onClose);
        updateButtons();
    }

    @Override
    public void tick() {
        if (loading != null && loading.isDone()) {
            try {
                options = loading.join();
                selected = options.isEmpty() ? null : options.get(0);
            } catch (CompletionException e) {
                if (e.getCause() instanceof StudioException error) {
                    show(describe(error), BAD);
                } else {
                    show(Component.translatable("hs.error.cli_failed", String.valueOf(e.getCause())), BAD);
                }
            }
            loading = null;
        }
        updateButtons();
    }

    private void updateButtons() {
        apply.active = !options.isEmpty();
        defaults.active = !options.isEmpty() && !overrides.isEmpty();
    }

    private String selectedValue(ArduinoCli.BoardOption option) {
        return overrides.getOrDefault(option.id(), option.defaultValue().id());
    }

    private String selectedLabel(ArduinoCli.BoardOption option) {
        String id = selectedValue(option);
        return option.values().stream().filter(value -> value.id().equals(id)).findFirst()
                .map(ArduinoCli.OptionValue::label).orElse(id);
    }

    private String formattedFqbn() {
        StringJoiner configuration = new StringJoiner(",");
        overrides.forEach((key, value) -> configuration.add(key + "=" + value));
        return configuration.length() == 0 ? board : board + ":" + configuration;
    }

    private void apply() {
        String fqbn = formattedFqbn();
        if (!ArduinoCli.isFqbn(fqbn)) {
            throw new StudioException("hs.error.board_format", fqbn);
        }
        studio.selectBoard(fqbn);
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = (width - 24) / 2;
        int rightX = 16 + left;
        text(graphics, Component.literal(board), 8, 24, width - 16, MUTED);
        text(graphics, Component.translatable("hs.board_options.option"), 8, 36, left, MUTED);
        text(graphics, Component.translatable("hs.board_options.value"), rightX, 36, width - rightX - 8, MUTED);
        panel(graphics, 8, 48, left, height - 96);
        panel(graphics, rightX, 48, width - rightX - 8, height - 96);
        categories.render(graphics, font, options.stream().map(option -> new ListView.Row<>(option,
                option.label() + "  " + selectedLabel(option), option.equals(selected))).toList(), mouseX, mouseY);
        choices.render(graphics, font, selected == null ? List.of() : selected.values().stream()
                .map(value -> new ListView.Row<>(value, value.label(), value.id().equals(selectedValue(selected))))
                .toList(), mouseX, mouseY);
        boolean failed = !message.getString().isEmpty();
        Component status = failed ? message : loading != null ? Component.translatable("hs.value.checking")
                : options.isEmpty() ? Component.translatable("hs.board_options.none") : Component.literal(formattedFqbn());
        text(graphics, status, 8, height - 41, width - 16, failed ? messageColor : MUTED);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && categories.click(mouseX, mouseY, option -> {
            selected = option;
            choices.resetScroll();
        })) {
            return true;
        }
        if (button == 0 && selected != null && choices.click(mouseX, mouseY, value -> {
            if (value.id().equals(selected.defaultValue().id())) {
                overrides.remove(selected.id());
            } else {
                overrides.put(selected.id(), value.id());
            }
        })) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        return categories.scroll(mouseX, mouseY, scrollY) || choices.scroll(mouseX, mouseY, scrollY)
                || super.scroll(mouseX, mouseY, scrollX, scrollY);
    }
}
