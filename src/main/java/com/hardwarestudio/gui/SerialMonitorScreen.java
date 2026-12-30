package com.hardwarestudio.gui;

import com.hardwarestudio.Studio;
import com.hardwarestudio.arduino.StudioException;
import com.hardwarestudio.serial.SerialMonitor;
import com.hardwarestudio.serial.SerialOutput;
import com.hardwarestudio.tasks.BuildJob;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

public final class SerialMonitorScreen extends StudioScreen {
    private static final int OUTPUT_TOP = 86;
    private static final int ROW = 10;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private final SerialMonitor monitor;
    private final String portAddress;
    private final BuildJob uploaded;
    private final List<FormattedCharSequence> wrapped = new ArrayList<>();
    private Map<SerialOutput.Line, List<FormattedCharSequence>> lineLayout = new IdentityHashMap<>();
    private long revision = -1;
    private int firstRow;
    private boolean follow = true;
    private boolean timestamps;
    private int autoAttempts;
    private long nextAttempt;
    private EditBox baud;
    private EditBox input;
    private EditBox search;
    private Button connection;
    private Button send;
    private Button followButton;
    private Button timestampButton;
    private Button lineEnding;
    private Button saveLog;
    private CompletableFuture<Path> saving;

    SerialMonitorScreen(Studio studio, Screen parent) {
        this(studio, parent, null);
    }

    public SerialMonitorScreen(Studio studio, Screen parent, BuildJob uploaded) {
        super("hs.title.serial", studio, parent);
        monitor = studio.serialMonitor;
        this.uploaded = uploaded;
        portAddress = uploaded == null ? studio.config.port : uploaded.port();
        autoAttempts = uploaded == null ? 0 : 5;
    }

    @Override
    protected void init() {
        int baudX = Math.min(115, width / 3);
        int initialBaud = uploaded == null ? studio.config.serialBaud : uploaded.serialBaud();
        baud = field("hs.serial.baud", baudX + 30, 25, 58, 8, baud == null ? Integer.toString(initialBaud) : baud.getValue());
        baud.setFilter(value -> value.chars().allMatch(ch -> ch >= '0' && ch <= '9'));
        connection = button("hs.serial.connect", baudX + 94, 24, width - baudX - 102, this::toggleConnection);
        button("hs.button.back", width - 68, 4, 60, this::onClose);
        search = field("hs.serial.search", 8, 63, width - 112, 256, search == null ? "" : search.getValue());
        search.setHint(Component.translatable("hs.serial.search"));
        search.setResponder(value -> {
            revision = -1;
            lineLayout.clear();
            firstRow = 0;
        });
        saveLog = button("hs.serial.save_log", width - 100, 62, 92, this::saveLog);

        int quarter = (width - 28) / 4;
        followButton = button("hs.serial.follow_on", 8, height - 51, quarter, () -> setFollow(!follow));
        timestampButton = button("hs.serial.time_off", 12 + quarter, height - 51, quarter, () -> {
            timestamps = !timestamps;
            lineLayout.clear();
            revision = -1;
            updateToggles();
        });
        button("hs.serial.clear", 16 + quarter * 2, height - 51, quarter, () -> monitor.output().clear());
        button("hs.serial.copy", 20 + quarter * 3, height - 51, quarter, this::copyOutput);
        input = field("hs.serial.input", 8, height - 24, width - 164, 1024,
                input == null ? "" : input.getValue());
        input.setHint(Component.translatable("hs.serial.input"));
        lineEnding = button("hs.serial.lf", width - 150, height - 25, 52, () -> {
            studio.config.serialCrLf = !studio.config.serialCrLf;
            studio.persist();
            updateToggles();
        });
        send = button("hs.serial.send", width - 94, height - 25, 86, this::send);
        updateToggles();
        lineLayout.clear();
        revision = -1;
        updateConnection();
    }

    private EditBox field(String key, int x, int y, int width, int length, String value) {
        EditBox field = new EditBox(font, x, y, width, 18, Component.translatable(key));
        field.setMaxLength(length);
        field.setValue(value);
        return addRenderableWidget(field);
    }

    private void toggleConnection() {
        autoAttempts = 0;
        show(Component.empty(), MUTED);
        SerialMonitor.State state = monitor.status().state();
        if (state == SerialMonitor.State.CONNECTED || state == SerialMonitor.State.CONNECTING) {
            monitor.disconnect();
        } else if (state != SerialMonitor.State.DISCONNECTING) {
            studio.connectSerial(portAddress, SerialMonitor.parseBaud(baud.getValue()),
                    uploaded == null || studio.matchesCurrentProject(uploaded));
        }
        updateConnection();
    }

    private void send() {
        show(Component.empty(), MUTED);
        monitor.send(input.getValue(), studio.config.serialCrLf);
        input.setValue("");
        setFocused(input);
    }

    private void copyOutput() {
        minecraft.keyboardHandler.setClipboard(outputText());
    }

    private String outputText() {
        return monitor.output().snapshotAfter(-1).lines().stream().map(this::lineText).collect(Collectors.joining("\n"));
    }

    private void saveLog() {
        show(Component.empty(), MUTED);
        saving = studio.saveSerialLog(outputText());
        saveLog.active = false;
    }

    @Override
    public void tick() {
        if (saving != null && saving.isDone()) {
            try {
                show(Component.translatable("hs.serial.saved", saving.join().toString()), GOOD);
            } catch (CompletionException e) {
                if (e.getCause() instanceof StudioException error) {
                    show(describe(error), BAD);
                } else {
                    show(Component.translatable("hs.error.io", String.valueOf(e.getCause())), BAD);
                }
            }
            saving = null;
        }
        tryAutoConnect();
        updateConnection();
    }

    private void tryAutoConnect() {
        if (autoAttempts == 0) {
            return;
        }
        SerialMonitor.Status status = monitor.status();
        if (status.state() == SerialMonitor.State.CONNECTED
                || status.error() != null && !status.error().key().equals("hs.serial.error.open")) {
            autoAttempts = 0;
            return;
        }
        if (status.state() == SerialMonitor.State.CONNECTING || status.state() == SerialMonitor.State.DISCONNECTING
                || nextAttempt != 0 && System.nanoTime() - nextAttempt < 0) {
            return;
        }
        autoAttempts--;
        nextAttempt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(750);
        try {
            studio.connectSerial(portAddress, SerialMonitor.parseBaud(baud.getValue()), false);
        } catch (StudioException e) {
            autoAttempts = 0;
            show(describe(e), BAD);
        }
    }

    private void updateConnection() {
        SerialMonitor.State state = monitor.status().state();
        boolean connected = state == SerialMonitor.State.CONNECTED;
        boolean connecting = state == SerialMonitor.State.CONNECTING;
        boolean disconnecting = state == SerialMonitor.State.DISCONNECTING;
        connection.active = !disconnecting;
        connection.setMessage(Component.translatable(connected || connecting || disconnecting
                ? "hs.serial.disconnect" : "hs.serial.connect"));
        baud.setEditable(!connected && !connecting && !disconnecting);
        send.active = connected;
        saveLog.active = saving == null;
    }

    private void setFollow(boolean enabled) {
        follow = enabled;
        updateToggles();
    }

    private void updateToggles() {
        followButton.setMessage(Component.translatable(follow ? "hs.serial.follow_on" : "hs.serial.follow_off"));
        timestampButton.setMessage(Component.translatable(timestamps ? "hs.serial.time_on" : "hs.serial.time_off"));
        lineEnding.setMessage(Component.translatable(studio.config.serialCrLf ? "hs.serial.crlf" : "hs.serial.lf"));
    }

    private String lineText(SerialOutput.Line line) {
        return timestamps ? "[" + CLOCK.format(line.time()) + "] " + line.text() : line.text();
    }

    private void wrap() {
        SerialOutput.Snapshot snapshot = monitor.output().snapshotAfter(revision);
        if (snapshot == null) {
            return;
        }
        revision = snapshot.revision();
        wrapped.clear();
        Map<SerialOutput.Line, List<FormattedCharSequence>> layout = new IdentityHashMap<>();
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        for (SerialOutput.Line line : snapshot.lines()) {
            if (!query.isEmpty() && !line.text().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            List<FormattedCharSequence> parts = lineLayout.get(line);
            if (parts == null) {
                parts = font.split(Component.literal(lineText(line)), width - 24);
                if (parts.isEmpty()) {
                    parts = List.of(FormattedCharSequence.EMPTY);
                }
            }
            layout.put(line, parts);
            wrapped.addAll(parts);
        }
        lineLayout = layout;
    }

    private int outputBottom() {
        return height - 56;
    }

    private int visibleRows() {
        return Math.max(1, (outputBottom() - OUTPUT_TOP - 4) / ROW);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int baudX = Math.min(115, width / 3);
        Component port = portAddress.isBlank() ? Component.translatable("hs.value.none") : Component.literal(portAddress);
        text(graphics, Component.translatable("hs.dashboard.port", port), 8, 30, baudX - 12, TEXT);
        text(graphics, Component.translatable("hs.serial.baud"), baudX, 30, 28, MUTED);
        SerialMonitor.Status status = monitor.status();
        Component statusText = status.error() == null
                ? Component.translatable("hs.serial.state." + status.state().name().toLowerCase(Locale.ROOT))
                : describe(status.error());
        int color = status.error() != null ? BAD : status.state() == SerialMonitor.State.CONNECTED ? GOOD : MUTED;
        boolean hasMessage = !message.getString().isEmpty();
        text(graphics, hasMessage ? message : statusText, 8, 49, width - 16, hasMessage ? messageColor : color);

        panel(graphics, 8, OUTPUT_TOP, width - 16, outputBottom() - OUTPUT_TOP);
        wrap();
        int shown = visibleRows();
        int lastStart = Math.max(0, wrapped.size() - shown);
        firstRow = follow ? lastStart : Math.min(firstRow, lastStart);
        graphics.enableScissor(8, OUTPUT_TOP, width - 8, outputBottom());
        for (int i = firstRow; i < Math.min(wrapped.size(), firstRow + shown); i++) {
            graphics.drawString(font, wrapped.get(i), 12, OUTPUT_TOP + 3 + (i - firstRow) * ROW, TEXT, false);
        }
        graphics.disableScissor();
    }

    @Override
    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= 8 && mouseX < width - 8 && mouseY >= OUTPUT_TOP && mouseY < outputBottom() && scrollY != 0) {
            int end = Math.max(0, wrapped.size() - visibleRows());
            firstRow = Math.max(0, Math.min(end, firstRow - (int) Math.signum(scrollY) * 3));
            if (firstRow < end && follow) {
                setFollow(false);
            }
            return true;
        }
        return super.scroll(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (getFocused() == input && send.active && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            guarded(this::send);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void removed() {
        monitor.disconnect();
    }
}
