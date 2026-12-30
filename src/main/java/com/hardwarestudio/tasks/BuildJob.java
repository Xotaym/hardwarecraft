package com.hardwarestudio.tasks;

import com.hardwarestudio.arduino.ArduinoCli;
import com.hardwarestudio.arduino.ProcessRunner;
import com.hardwarestudio.arduino.SketchSettings;
import com.hardwarestudio.arduino.StudioException;
import com.hardwarestudio.editor.SketchStore;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

public final class BuildJob implements Runnable {
    private static final int MAX_LINES = 5000;

    public enum State {
        COMPILING, UPLOADING, COMPILED, UPLOADED, FAILED, CANCELLED
    }

    public record Line(String text, boolean error, SourceDiagnostic source) {
    }

    public record Compilation(Path directory, String fingerprint) {
    }

    public record Request(String cliPath, String fqbn, String port, boolean upload, String name, String text,
                          Path source, Path workspace, Map<String, String> files, Compilation compilation, int serialBaud) {
        public Request(String cliPath, String fqbn, String port, boolean upload, String name, String text,
                       Path source, Path workspace) {
            this(cliPath, fqbn, port, upload, name, text, source, workspace, Map.of(), null, 115200);
        }

        public Request fromCompilation(Compilation output) {
            return new Request(cliPath, fqbn, port, true, name, text, source, workspace, files, output, serialBaud);
        }
    }

    private final Request request;
    private final CompletableFuture<Void> serialRelease;
    private final Deque<Line> lines = new ArrayDeque<>();
    private final ProcessRunner runner = new ProcessRunner();
    private volatile State state;
    private volatile StudioException failure;
    private volatile int exitCode = -1;
    private volatile int version;
    private volatile Path logFile;
    private volatile Path outputDirectory;
    private volatile Compilation newCompilation;
    private Path diagnosticRoot;
    private Set<String> diagnosticFiles = Set.of();
    private BufferedWriter log;

    public BuildJob(Request request) {
        this(request, CompletableFuture.completedFuture(null));
    }

    public BuildJob(Request request, CompletableFuture<Void> serialRelease) {
        this.request = request;
        this.serialRelease = serialRelease;
        state = request.compilation() == null ? State.COMPILING : State.UPLOADING;
    }

    @Override
    public void run() {
        State result = State.FAILED;
        try {
            if (runner.isCancelled()) {
                return;
            }
            Path jobs = Files.createDirectories(request.workspace().resolve("jobs"));
            Path directory = Files.createTempDirectory(jobs, "job-");
            logFile = directory.resolve("output.log");
            try (BufferedWriter writer = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8)) {
                log = writer;
                try {
                    serialRelease.get();
                    result = runner.isCancelled() ? State.CANCELLED : execute(directory);
                } catch (ExecutionException e) {
                    recordFailure(e.getCause() instanceof StudioException error ? error
                            : new StudioException("hs.serial.error.close", request.port()));
                } catch (StudioException e) {
                    recordFailure(e);
                } catch (IOException e) {
                    recordFailure(new StudioException("hs.error.io", String.valueOf(e.getMessage())));
                } catch (RuntimeException e) {
                    recordFailure(new StudioException("hs.error.cli_failed", String.valueOf(e.getMessage())));
                } finally {
                    log = null;
                }
            }
        } catch (IOException e) {
            recordFailure(new StudioException("hs.error.io", String.valueOf(e.getMessage())));
            result = State.FAILED;
        } catch (InterruptedException e) {
            result = State.CANCELLED;
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            recordFailure(new StudioException("hs.error.cli_failed", String.valueOf(e.getMessage())));
        } finally {
            state = runner.isCancelled() ? State.CANCELLED : result;
            version++;
        }
    }

    private State execute(Path directory) throws IOException, InterruptedException {
        SketchStore.requireName(request.name());
        ArduinoCli cli = ArduinoCli.locate(request.cliPath());
        Path staging = Files.createDirectory(directory.resolve("source"));
        try {
            Path source = SketchStore.sketchFile(staging, request.name());
            SketchStore.copyProjectFiles(request.source(), source, request.files().keySet());
            SketchStore.write(source, request.text());
            for (var entry : request.files().entrySet()) {
                SketchStore.write(SketchStore.projectFile(source, entry.getKey()), entry.getValue());
            }
            SketchSettings.prepareBuild(source);
            diagnosticRoot = source.getParent();
            var sourceFiles = new HashSet<>(SketchStore.projectFiles(source));
            sourceFiles.add(source.getFileName().toString());
            diagnosticFiles = Set.copyOf(sourceFiles);
            String fingerprint = SketchStore.fingerprint(diagnosticRoot);
            Path output;
            if (request.compilation() == null) {
                output = Files.createDirectory(directory.resolve("out"));
                if (!step(cli.compileCommand(request.fqbn(), output, source.getParent()))) {
                    return State.FAILED;
                }
                newCompilation = new Compilation(output, fingerprint);
            } else {
                output = request.compilation().directory();
                if (!Files.isDirectory(output) || !fingerprint.equals(request.compilation().fingerprint())) {
                    throw new StudioException("hs.error.compile_first");
                }
            }
            outputDirectory = output;
            if (!request.upload() || runner.isCancelled()) {
                return State.COMPILED;
            }
            state = State.UPLOADING;
            version++;
            if (cli.ports(runner).stream().noneMatch(p -> p.address().equals(request.port()))) {
                throw new StudioException("hs.error.port");
            }
            return step(cli.uploadCommand(request.port(), request.fqbn(), output, source.getParent()))
                    ? State.UPLOADED : State.FAILED;
        } finally {
            try (var files = Files.walk(staging)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            } catch (IOException e) {
                append("Unable to remove temporary sketch: " + e.getMessage(), true);
            }
        }
    }

    private boolean step(List<String> command) throws IOException, InterruptedException {
        append("> " + String.join(" ", command), false);
        exitCode = runner.run(command, 0, this::append);
        return exitCode == 0;
    }

    private void recordFailure(StudioException error) {
        failure = error;
        append(error.key() + " " + java.util.Arrays.toString(error.args()), true);
    }

    private synchronized void append(String text, boolean error) {
        if (log != null) {
            try {
                log.write(text);
                log.newLine();
                log.flush();
            } catch (IOException ignored) {
                log = null;
            }
        }
        lines.addLast(new Line(text, error,
                SourceDiagnostic.parse(text, diagnosticRoot, request.name() + ".ino", diagnosticFiles)));
        if (lines.size() > MAX_LINES) {
            lines.removeFirst();
        }
        version++;
    }

    public synchronized List<Line> lines() {
        return List.copyOf(lines);
    }

    public void cancel() {
        runner.cancel();
    }

    public boolean running() {
        return state == State.COMPILING || state == State.UPLOADING;
    }

    public boolean usesSerialPort() {
        return request.upload() && running();
    }

    public State state() {
        return state;
    }

    public StudioException failure() {
        return failure;
    }

    public int exitCode() {
        return exitCode;
    }

    public int version() {
        return version;
    }

    public Path logFile() {
        return logFile;
    }

    public Path outputDirectory() {
        return outputDirectory;
    }

    public boolean producedCompilation() {
        return !running() && newCompilation != null;
    }

    public Compilation compilationFor(Request current) {
        if (producedCompilation() && request.cliPath().equals(current.cliPath())
                && request.fqbn().equals(current.fqbn()) && request.name().equals(current.name())
                && request.text().equals(current.text()) && Objects.equals(request.source(), current.source())) {
            return newCompilation;
        }
        return null;
    }

    public boolean matchesProject(String name, Path source) {
        return request.name().equals(name) && Objects.equals(request.source(), source);
    }

    public String port() {
        return request.port();
    }

    public int serialBaud() {
        return request.serialBaud();
    }
}
