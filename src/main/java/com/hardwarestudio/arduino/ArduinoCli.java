package com.hardwarestudio.arduino;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class ArduinoCli {
    private static final Pattern FQBN = Pattern.compile(
            "[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+(:[A-Za-z0-9_.=,-]+)?");

    public record Port(String address, String label, List<Board> matchingBoards) {
    }

    public record Board(String name, String fqbn) {
    }

    public record OptionValue(String id, String label, boolean selected) {
    }

    public record BoardOption(String id, String label, List<OptionValue> values) {
        public OptionValue defaultValue() {
            return values.stream().filter(OptionValue::selected).findFirst().orElse(values.get(0));
        }
    }

    private final Path executable;

    private ArduinoCli(Path executable) {
        this.executable = executable;
    }

    public static boolean isFqbn(String value) {
        return value != null && FQBN.matcher(value).matches();
    }

    public static String boardId(String fqbn) {
        String[] parts = fqbn.split(":", 4);
        return parts.length == 4 ? String.join(":", parts[0], parts[1], parts[2]) : fqbn;
    }

    public static ArduinoCli locate(String configured) {
        boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
        String value = configured == null ? "" : configured.trim().replace("\"", "");
        if (value.isEmpty()) {
            value = "arduino-cli";
        }
        try {
            if (value.contains("/") || value.contains("\\")) {
                Path path = Path.of(value);
                if (path.isAbsolute() && usable(path, windows)) {
                    return new ArduinoCli(path);
                }
            } else {
                String fileName = windows && !value.toLowerCase(Locale.ROOT).endsWith(".exe") ? value + ".exe" : value;
                String pathVariable = System.getenv("PATH");
                if (pathVariable != null) {
                    for (String entry : pathVariable.split(Pattern.quote(File.pathSeparator))) {
                        if (entry.isBlank()) {
                            continue;
                        }
                        Path directory = Path.of(entry.replace("\"", ""));
                        Path candidate = directory.resolve(fileName);
                        if (directory.isAbsolute() && usable(candidate, windows)) {
                            return new ArduinoCli(candidate);
                        }
                    }
                }
            }
        } catch (InvalidPathException e) {
            throw new StudioException("hs.error.cli_missing");
        }
        throw new StudioException("hs.error.cli_missing");
    }

    private static boolean usable(Path path, boolean windows) {
        if (!Files.isRegularFile(path)) {
            return false;
        }
        if (windows) {
            return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".exe");
        }
        return Files.isExecutable(path);
    }

    public String version(ProcessRunner runner) throws InterruptedException {
        JsonObject root = json(runner, "version");
        return text(root, "VersionString");
    }

    public List<Port> ports(ProcessRunner runner) throws InterruptedException {
        return parsePorts(json(runner, "board", "list"));
    }

    public List<Board> boards(ProcessRunner runner) throws InterruptedException {
        return parseBoards(json(runner, "board", "listall"));
    }

    public List<BoardOption> boardOptions(ProcessRunner runner, String fqbn) throws InterruptedException {
        requireFqbn(fqbn);
        JsonObject details = json(runner, "board", "details", "--fqbn", boardId(fqbn));
        List<BoardOption> options = new ArrayList<>();
        JsonElement list = details.get("config_options");
        if (list == null || !list.isJsonArray()) {
            return List.of();
        }
        for (JsonElement element : list.getAsJsonArray()) {
            JsonObject option = element.getAsJsonObject();
            List<OptionValue> values = new ArrayList<>();
            for (JsonElement item : option.getAsJsonArray("values")) {
                JsonObject value = item.getAsJsonObject();
                values.add(new OptionValue(text(value, "value"), text(value, "value_label"),
                        "true".equalsIgnoreCase(text(value, "selected"))));
            }
            if (!values.isEmpty()) {
                options.add(new BoardOption(text(option, "option"), text(option, "option_label"), List.copyOf(values)));
            }
        }
        return List.copyOf(options);
    }

    static List<Port> parsePorts(JsonObject root) {
        List<Port> ports = new ArrayList<>();
        if (root.has("detected_ports") && root.get("detected_ports").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("detected_ports")) {
                JsonObject entry = element.getAsJsonObject();
                if (!entry.has("port")) {
                    continue;
                }
                JsonObject port = entry.getAsJsonObject("port");
                String address = text(port, "address");
                if (address.isEmpty() || address.startsWith("-") || !"serial".equals(text(port, "protocol"))) {
                    continue;
                }
                List<Board> matches = new ArrayList<>();
                JsonElement matching = entry.get("matching_boards");
                if (matching != null && matching.isJsonArray()) {
                    for (JsonElement match : matching.getAsJsonArray()) {
                        if (match.isJsonObject()) {
                            JsonObject board = match.getAsJsonObject();
                            matches.add(new Board(text(board, "name"), text(board, "fqbn")));
                        }
                    }
                }
                String label = text(port, "label");
                if (label.isBlank() || label.equals(address)) {
                    label = text(port, "protocol_label");
                }
                ports.add(new Port(address, label, List.copyOf(matches)));
            }
        }
        return ports;
    }

    static List<Board> parseBoards(JsonObject root) {
        List<Board> boards = new ArrayList<>();
        if (root.has("boards") && root.get("boards").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("boards")) {
                JsonObject board = element.getAsJsonObject();
                String fqbn = text(board, "fqbn");
                if (isFqbn(fqbn)) {
                    boards.add(new Board(text(board, "name"), fqbn));
                }
            }
        }
        boards.sort(Comparator.comparing(Board::name, String.CASE_INSENSITIVE_ORDER));
        return boards;
    }

    public List<String> compileCommand(String fqbn, Path outputDir, Path sketchDir) {
        requireFqbn(fqbn);
        return List.of(executable.toString(), "compile", "--no-color", "--fqbn", fqbn,
                "--output-dir", outputDir.toString(), sketchDir.toString());
    }

    public List<String> uploadCommand(String port, String fqbn, Path inputDir, Path sketchDir) {
        requireFqbn(fqbn);
        if (port == null || port.isBlank() || port.startsWith("-")) {
            throw new StudioException("hs.error.port");
        }
        return List.of(executable.toString(), "upload", "--no-color", "-p", port, "--protocol", "serial", "--fqbn", fqbn,
                "--input-dir", inputDir.toString(), sketchDir.toString());
    }

    private static void requireFqbn(String fqbn) {
        if (!isFqbn(fqbn)) {
            throw new StudioException("hs.error.board");
        }
    }

    private JsonObject json(ProcessRunner runner, String... args) throws InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        command.addAll(List.of(args));
        command.add("--json");
        StringBuilder out = new StringBuilder();
        StringBuilder err = new StringBuilder();
        try {
            int code = runner.run(command, 60, (line, error) -> {
                StringBuilder target = error ? err : out;
                synchronized (target) {
                    target.append(line).append('\n');
                }
            });
            if (runner.isCancelled()) {
                throw new InterruptedException();
            }
            if (code != 0) {
                String message = err.toString().isBlank() ? out.toString() : err.toString();
                throw new StudioException("hs.error.cli_failed", message.strip());
            }
            return JsonParser.parseString(out.toString()).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            if (e instanceof StudioException studio) {
                throw studio;
            }
            throw new StudioException("hs.error.cli_failed", String.valueOf(e.getMessage()));
        }
    }

    private static String text(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : "";
    }
}
