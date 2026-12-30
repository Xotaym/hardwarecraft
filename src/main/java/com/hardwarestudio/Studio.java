package com.hardwarestudio;

import com.hardwarestudio.arduino.ArduinoCli;
import com.hardwarestudio.arduino.ProcessRunner;
import com.hardwarestudio.arduino.SketchSettings;
import com.hardwarestudio.arduino.StudioException;
import com.hardwarestudio.config.ModConfig;
import com.hardwarestudio.editor.ProjectDrafts;
import com.hardwarestudio.editor.SketchStore;
import com.hardwarestudio.editor.TextDocument;
import com.hardwarestudio.serial.SerialMonitor;
import com.hardwarestudio.tasks.BuildJob;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Studio {
    private static final String TEMPLATE = """
            void setup() {
              pinMode(LED_BUILTIN, OUTPUT);
            }

            void loop() {
              digitalWrite(LED_BUILTIN, HIGH);
              delay(500);
              digitalWrite(LED_BUILTIN, LOW);
              delay(500);
            }
            """;

    private final Path configFile;
    private final Path gameDir;
    private final Path workspace;
    private final ExecutorService executor = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "hardwarestudio-worker");
        thread.setDaemon(true);
        return thread;
    });

    public final ModConfig config;
    public final TextDocument document;
    public final SerialMonitor serialMonitor;
    private final ProjectDrafts projectDrafts = new ProjectDrafts();
    private int projectVersion;
    private BuildJob job;
    private BuildJob lastCompilation;
    private BuildJob serialHandled;

    private record Discovery(String version, List<ArduinoCli.Port> ports, List<ArduinoCli.Board> boards,
                             StudioException error) {
    }

    private static final Discovery EMPTY_DISCOVERY = new Discovery("", List.of(), List.of(), null);
    private static final Path DEFAULT_SKETCH_DIR = Path.of("hardwarestudio", "sketches");
    private volatile Discovery discovery = EMPTY_DISCOVERY;
    private volatile boolean refreshing;
    private String requestedCliPath;
    private ProcessRunner discoveryRunner;
    private boolean closed;

    public Studio(Path configDir, Path gameDir) {
        configFile = configDir.resolve("hardwarestudio.json");
        this.gameDir = gameDir.toAbsolutePath().normalize();
        workspace = this.gameDir.resolve("hardwarestudio").resolve("workspace");
        serialMonitor = new SerialMonitor(workspace.resolve("serial-capture"));
        config = ModConfig.load(configFile, DEFAULT_SKETCH_DIR);
        document = new TextDocument(config.draftText == null ? TEMPLATE : config.draftText);
        projectDrafts.restore(config.draftFiles);
        restoreSavedDraft();
        restoreSketchSettings(source());
    }

    public synchronized void refresh() {
        if (closed) {
            return;
        }
        if (!config.cliPath.equals(requestedCliPath)) {
            discovery = EMPTY_DISCOVERY;
            if (discoveryRunner != null) {
                discoveryRunner.cancel();
            }
        }
        requestedCliPath = config.cliPath;
        if (refreshing) {
            return;
        }
        refreshing = true;
        executor.execute(this::discover);
    }

    private void discover() {
        while (true) {
            String path;
            ProcessRunner runner = new ProcessRunner();
            synchronized (this) {
                if (closed) {
                    refreshing = false;
                    return;
                }
                path = requestedCliPath;
                discoveryRunner = runner;
            }
            Discovery result = inspectCli(path, runner);
            synchronized (this) {
                discoveryRunner = null;
                if (closed || path.equals(requestedCliPath) && !runner.isCancelled()) {
                    if (!closed) {
                        discovery = result;
                    }
                    refreshing = false;
                    return;
                }
            }
        }
    }

    private static Discovery inspectCli(String path, ProcessRunner runner) {
        String version = "";
        List<ArduinoCli.Board> boards = List.of();
        List<ArduinoCli.Port> ports = List.of();
        try {
            ArduinoCli cli = ArduinoCli.locate(path);
            version = cli.version(runner);
            boards = List.copyOf(cli.boards(runner));
            ports = List.copyOf(cli.ports(runner));
            return new Discovery(version, ports, boards, null);
        } catch (StudioException e) {
            return new Discovery(version, ports, boards, e);
        } catch (InterruptedException e) {
            return EMPTY_DISCOVERY;
        } catch (RuntimeException e) {
            return new Discovery(version, ports, boards,
                    new StudioException("hs.error.cli_failed", String.valueOf(e.getMessage())));
        }
    }

    public boolean refreshing() {
        return refreshing;
    }

    public String cliVersion() {
        return discovery.version();
    }

    public StudioException cliError() {
        return discovery.error();
    }

    public List<ArduinoCli.Port> ports() {
        return discovery.ports();
    }

    public List<ArduinoCli.Board> boards() {
        return discovery.boards();
    }

    public boolean portConnected() {
        return ports().stream().anyMatch(p -> p.address().equals(config.port));
    }

    public BuildJob job() {
        return job;
    }

    public void connectSerial(String port, int baud, boolean remember) {
        if (job != null && job.usesSerialPort()) {
            throw new StudioException("hs.serial.error.upload");
        }
        if (remember && !port.isBlank()) {
            setSerialBaud(baud);
        }
        serialMonitor.connect(port, baud);
    }

    public void selectBoard(String fqbn) {
        if (!ArduinoCli.isFqbn(fqbn)) {
            throw new StudioException("hs.error.board_format", fqbn);
        }
        storeSketchSettings(new SketchSettings(fqbn, null, null), fqbn, config.port, config.serialBaud);
        config.fqbn = fqbn;
        persist();
    }

    public void selectPort(String port) {
        storeSketchSettings(new SketchSettings(null, port, config.serialBaud), config.fqbn, port, config.serialBaud);
        config.port = port;
        persist();
    }

    public void setSerialBaud(int baud) {
        if (baud <= 0) {
            throw new StudioException("hs.serial.error.baud");
        }
        if (config.serialBaud != baud) {
            storeSketchSettings(new SketchSettings(null, null, baud), config.fqbn, config.port, baud);
            config.serialBaud = baud;
            persist();
        }
    }

    private void storeSketchSettings(SketchSettings change, String fqbn, String port, int baud) {
        Path sketch = source();
        SketchSettings settings = SketchSettings.exists(sketch) ? change : new SketchSettings(fqbn, port, baud);
        settings.write(sketch);
    }

    private void restoreSketchSettings(Path sketch) {
        try {
            SketchSettings settings = SketchSettings.read(sketch);
            if (settings != null) {
                config.fqbn = ArduinoCli.isFqbn(settings.fqbn()) ? settings.fqbn() : "";
                config.port = settings.port() == null ? "" : settings.port();
                config.serialBaud = settings.baud() == null ? ModConfig.DEFAULT_SERIAL_BAUD : settings.baud();
            }
        } catch (StudioException error) {
            HardwareStudioClient.LOGGER.warn("Could not read sketch settings: {}", java.util.Arrays.toString(error.args()));
        }
    }

    public boolean takeAutoSerial(BuildJob candidate) {
        if (candidate == null || candidate == serialHandled || candidate.state() != BuildJob.State.UPLOADED) {
            return false;
        }
        serialHandled = candidate;
        return config.serialAutoOpen;
    }

    public CompletableFuture<List<ArduinoCli.BoardOption>> boardOptions(String fqbn) {
        String path = config.cliPath;
        return CompletableFuture.supplyAsync(() -> {
            try {
                return ArduinoCli.locate(path).boardOptions(new ProcessRunner(), fqbn);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new StudioException("hs.error.cli_failed", "interrupted");
            } catch (StudioException e) {
                throw e;
            } catch (RuntimeException e) {
                throw new StudioException("hs.error.cli_failed", String.valueOf(e.getMessage()));
            }
        }, executor);
    }

    public CompletableFuture<Path> saveSerialLog(String displayed) {
        Path capture = serialMonitor.capture();
        return CompletableFuture.supplyAsync(() -> {
            Path file = null;
            try {
                Path logs = Files.createDirectories(gameDir.resolve("hardwarestudio").resolve("logs"));
                file = Files.createTempFile(logs, "serial-", ".log");
                if (capture == null) {
                    Files.writeString(file, displayed);
                } else {
                    Files.copy(capture, file, StandardCopyOption.REPLACE_EXISTING);
                }
                return gameDir.relativize(file);
            } catch (IOException e) {
                if (file != null) {
                    try {
                        Files.deleteIfExists(file);
                    } catch (IOException ignored) {
                    }
                }
                throw new StudioException("hs.error.io", String.valueOf(e.getMessage()));
            }
        }, executor);
    }

    public void build(boolean upload) {
        startBuild(upload, false);
    }

    public void upload() {
        startBuild(true, true);
    }

    private void startBuild(boolean upload, boolean reuseCompilation) {
        if (job != null && job.running()) {
            return;
        }
        SketchStore.requireName(config.draftName);
        String fqbn = config.fqbn.strip();
        if (fqbn.isEmpty()) {
            throw new StudioException("hs.error.board_missing");
        }
        if (!ArduinoCli.isFqbn(fqbn)) {
            throw new StudioException("hs.error.board_format", fqbn);
        }
        if (upload && config.port.isBlank()) {
            throw new StudioException("hs.error.port");
        }
        if (job != null && job.producedCompilation()) {
            lastCompilation = job;
        }
        BuildJob.Request request = new BuildJob.Request(config.cliPath, fqbn, config.port, upload,
                config.draftName, document.text(), source(), workspace, projectDrafts.changes(), null, config.serialBaud);
        if (reuseCompilation) {
            BuildJob.Compilation output = lastCompilation == null ? null : lastCompilation.compilationFor(request);
            if (output == null) {
                throw new StudioException("hs.error.compile_first");
            }
            request = request.fromCompilation(output);
        }
        persist();
        job = new BuildJob(request, upload ? serialMonitor.disconnect() : CompletableFuture.completedFuture(null));
        executor.execute(job);
    }

    public Path sketchRoot() {
        return sketchRoot(config.sketchDir);
    }

    public Path sketchRoot(String value) {
        try {
            return value.isBlank() ? gameDir.resolve(DEFAULT_SKETCH_DIR) : gameDir.resolve(Path.of(value)).normalize();
        } catch (InvalidPathException e) {
            throw new StudioException("hs.error.io", value);
        }
    }

    private Path source() {
        try {
            return config.draftSource.isBlank() ? null : gameDir.resolve(Path.of(config.draftSource)).normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    public boolean dirty() {
        return config.savedDraftName == null || config.savedDraftName.isEmpty()
                || !config.draftName.equals(config.savedDraftName) || !document.text().equals(config.savedDraftText)
                || projectDrafts.dirty();
    }

    public int projectVersion() {
        return projectVersion;
    }

    public List<String> projectFiles() {
        return projectDrafts.names(source());
    }

    public TextDocument projectFile(String name) {
        return name.isEmpty() ? document : projectDrafts.open(source(), name);
    }

    public void createProjectFile(String name) {
        projectDrafts.create(SketchStore.sketchFile(sketchRoot(), config.draftName), source(), name);
        persist();
    }

    public boolean matchesCurrentProject(BuildJob build) {
        return build.matchesProject(config.draftName, source());
    }

    public boolean wouldOverwrite() {
        Path target = SketchStore.sketchFile(sketchRoot(), config.draftName);
        return Files.exists(target) && !SketchStore.sameFile(target, source());
    }

    public Path save() {
        Path target = SketchStore.sketchFile(sketchRoot(), config.draftName);
        projectDrafts.save(source(), target);
        SketchStore.write(target, document.text());
        config.draftSource = storedPath(target);
        markSaved();
        projectDrafts.markSaved();
        persist();
        new SketchSettings(config.fqbn, config.port, config.serialBaud).write(target);
        return target;
    }

    public void open(String name) {
        Path file = SketchStore.sketchFile(sketchRoot(), name);
        replace(name, SketchStore.read(file), file, true);
    }

    public void importFile(Path file) {
        if (!SketchStore.isIno(file)) {
            throw new StudioException("hs.error.sketch_extension");
        }
        String fileName = file.getFileName().toString();
        String name = fileName.substring(0, fileName.length() - 4).replaceAll("[^A-Za-z0-9_.-]", "_")
                .replaceFirst("^[.-]", "_");
        if (name.length() > 63) {
            name = name.substring(0, 63);
        }
        name = name.replaceFirst("\\.+$", "");
        try {
            SketchStore.requireName(name);
        } catch (StudioException e) {
            name = "sketch";
        }
        replace(name, SketchStore.read(file), file, false);
    }

    public void newSketch() {
        replace("sketch", TEMPLATE, null, false);
    }

    private void replace(String name, String text, Path source, boolean saved) {
        document.load(text);
        projectDrafts.clear();
        projectVersion++;
        config.draftName = name;
        config.draftSource = source == null ? "" : storedPath(source);
        config.savedDraftName = "";
        config.savedDraftText = null;
        restoreSketchSettings(source);
        if (saved) {
            markSaved();
        }
        persist();
    }

    private String storedPath(Path path) {
        Path absolute = path.toAbsolutePath().normalize();
        return (absolute.startsWith(gameDir) ? gameDir.relativize(absolute) : absolute).toString();
    }

    private void markSaved() {
        config.savedDraftName = config.draftName;
        config.savedDraftText = document.text();
    }

    private void restoreSavedDraft() {
        if (config.savedDraftName != null) {
            return;
        }
        config.savedDraftName = "";
        Path file = source();
        if (file != null && Files.isRegularFile(file)) {
            try {
                config.savedDraftText = SketchStore.read(file);
                String name = file.getFileName().toString();
                config.savedDraftName = name.substring(0, name.lastIndexOf('.'));
            } catch (StudioException | IndexOutOfBoundsException ignored) {
                config.savedDraftName = "";
            }
        } else if (config.draftText == null && !config.draftDirty) {
            markSaved();
        }
    }

    public void persist() {
        config.draftText = document.text();
        config.draftFiles = projectDrafts.drafts();
        config.draftDirty = dirty();
        try {
            config.save(configFile);
        } catch (IOException e) {
            HardwareStudioClient.LOGGER.warn("Config save failed", e);
        }
    }

    public synchronized void shutdown() {
        closed = true;
        if (job != null) {
            job.cancel();
        }
        serialMonitor.close();
        persist();
        executor.shutdownNow();
    }
}
