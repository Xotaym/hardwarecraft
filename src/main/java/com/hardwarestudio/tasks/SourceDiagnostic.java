package com.hardwarestudio.tasks;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.Pattern;

public record SourceDiagnostic(String file, int line, int column) {
    private static final Pattern ERROR = Pattern.compile("^(.+?):([1-9]\\d*)(?::([1-9]\\d*))?:\\s*(?:fatal\\s+)?error:");

    static SourceDiagnostic parse(String message, Path root, String primary, Set<String> files) {
        if (root == null) {
            return null;
        }
        var match = ERROR.matcher(message.stripLeading());
        if (!match.find()) {
            return null;
        }
        try {
            Path file = Path.of(match.group(1));
            Path absolute = root.resolve(file).normalize();
            if (!absolute.startsWith(root)) {
                return null;
            }
            String relative = root.relativize(absolute).toString().replace('\\', '/');
            if (!files.contains(relative)) {
                return null;
            }
            int row = Integer.parseInt(match.group(2));
            int column = match.group(3) == null ? 1 : Integer.parseInt(match.group(3));
            return new SourceDiagnostic(relative.equals(primary) ? "" : relative, row, column);
        } catch (InvalidPathException | NumberFormatException e) {
            return null;
        }
    }
}
