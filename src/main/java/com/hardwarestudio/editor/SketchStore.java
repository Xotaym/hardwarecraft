package com.hardwarestudio.editor;

import com.hardwarestudio.arduino.StudioException;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class SketchStore {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_.-]{0,62}");
    private static final Pattern RESERVED = Pattern.compile("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?");

    private SketchStore() {
    }

    public static void requireName(String name) {
        if (!validName(name)) {
            throw new StudioException("hs.error.name");
        }
    }

    private static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches() && !name.endsWith(".")
                && !RESERVED.matcher(name).matches();
    }

    public static Path sketchFile(Path root, String name) {
        requireName(name);
        return root.resolve(name).resolve(name + ".ino").toAbsolutePath().normalize();
    }

    public static boolean isIno(Path file) {
        return file.getFileName() != null && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ino");
    }

    public static boolean isProjectCode(String name) {
        return name.toLowerCase(Locale.ROOT).matches(".+\\.(ino|pde|c|cc|cpp|cxx|h|hh|hpp|hxx|s)");
    }

    public static Path projectFile(Path primary, String name) {
        String[] parts = name.split("/", -1);
        if (!isProjectCode(name) || parts.length > 1 && !parts[0].equals("src")
                || parts.length == 1 && primary.getFileName().toString().equalsIgnoreCase(name)) {
            throw new StudioException("hs.project.error.name");
        }
        Path file = primary.getParent();
        for (String part : parts) {
            if (part.isBlank() || part.endsWith(".") || part.endsWith(" ") || RESERVED.matcher(part).matches()
                    || part.chars().anyMatch(character -> character < 32 || "\\:*?\"<>|".indexOf(character) >= 0)) {
                throw new StudioException("hs.project.error.name");
            }
            file = file.resolve(part);
            if (Files.isSymbolicLink(file)) {
                throw new StudioException("hs.project.error.link", name);
            }
        }
        return file;
    }

    public static List<String> projectFiles(Path primary) {
        if (primary == null || !conventionalSketch(primary) || !Files.isDirectory(primary.getParent())) {
            return List.of();
        }
        Path parent = primary.getParent();
        List<String> files = new ArrayList<>();
        try (var entries = Files.list(parent)) {
            entries.filter(path -> !path.equals(primary)).filter(SketchStore::editableCode)
                    .forEach(path -> files.add(path.getFileName().toString()));
        } catch (IOException | UncheckedIOException e) {
            throw new StudioException("hs.error.io", String.valueOf(e.getMessage()));
        }
        Path src = parent.resolve("src");
        if (Files.isDirectory(src, LinkOption.NOFOLLOW_LINKS)) {
            try (var entries = Files.walk(src)) {
                entries.filter(SketchStore::editableCode)
                        .map(parent::relativize).map(Path::toString).map(name -> name.replace('\\', '/'))
                        .forEach(files::add);
            } catch (IOException | UncheckedIOException e) {
                throw new StudioException("hs.error.io", String.valueOf(e.getMessage()));
            }
        }
        return files.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private static boolean editableCode(Path path) {
        return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && isProjectCode(path.getFileName().toString());
    }

    public static String fingerprint(Path root) throws IOException {
        MessageDigest combined;
        MessageDigest content;
        try {
            combined = MessageDigest.getInstance("SHA-256");
            content = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (var files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                combined.update(root.relativize(file).toString().getBytes(StandardCharsets.UTF_8));
                combined.update((byte) 0);
                try (var data = new DigestInputStream(Files.newInputStream(file), content)) {
                    data.transferTo(OutputStream.nullOutputStream());
                }
                combined.update(content.digest());
            }
        }
        return HexFormat.of().formatHex(combined.digest());
    }

    public static List<String> list(Path root) {
        List<String> names = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return names;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root, Files::isDirectory)) {
            for (Path directory : stream) {
                String name = directory.getFileName().toString();
                if (validName(name) && Files.isRegularFile(directory.resolve(name + ".ino"))) {
                    names.add(name);
                }
            }
        } catch (IOException e) {
            throw new StudioException("hs.error.io", String.valueOf(e.getMessage()));
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new StudioException("hs.error.io", String.valueOf(e.getMessage()));
        }
    }

    public static void write(Path file, String text) {
        try {
            writeAtomically(file, text);
        } catch (IOException e) {
            throw new StudioException("hs.error.io", String.valueOf(e.getMessage()));
        }
    }

    public static void writeAtomically(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), ".hardwarestudio-", ".tmp");
        try {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static boolean sameFile(Path first, Path second) {
        if (first == null || second == null) {
            return false;
        }
        if (first.equals(second)) {
            return true;
        }
        try {
            return Files.isSameFile(first, second);
        } catch (IOException e) {
            return false;
        }
    }

    public static void copyProjectFiles(Path source, Path target) {
        copyProjectFiles(source, target, Set.of());
    }

    public static void copyProjectFiles(Path source, Path target, Set<String> overrides) {
        if (source == null || source.getParent() == null || !Files.isDirectory(source.getParent())
                || !conventionalSketch(source) || sameFile(source.getParent(), target.getParent())) {
            return;
        }
        try {
            Path original = source.getParent().toRealPath();
            Path destination = target.getParent();
            Path ancestor = destination;
            while (ancestor.getParent() != null && Files.notExists(ancestor)) {
                ancestor = ancestor.getParent();
            }
            destination = ancestor.toRealPath().resolve(ancestor.relativize(destination));
            Path primary = destination.resolve(target.getFileName());
            if (destination.startsWith(original.resolve("src")) || destination.startsWith(original.resolve("data"))) {
                throw new StudioException("hs.error.sketch_nested");
            }
            List<Path> files = new ArrayList<>();
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(original)) {
                for (Path entry : entries) {
                    if (Files.isRegularFile(entry) && !sameFile(entry, source)) {
                        files.add(entry);
                    }
                }
            }
            for (String folder : List.of("src", "data")) {
                Path directory = original.resolve(folder);
                if (Files.isDirectory(directory)) {
                    Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                            if (Files.isRegularFile(file)) {
                                files.add(file);
                            }
                            return FileVisitResult.CONTINUE;
                        }
                    });
                }
            }
            files.removeIf(file -> overrides.contains(original.relativize(file).toString().replace('\\', '/')));
            for (Path file : files) {
                Path copy = destination.resolve(original.relativize(file));
                if (copy.equals(primary) || Files.exists(copy, LinkOption.NOFOLLOW_LINKS)
                        && (!Files.isRegularFile(copy) || Files.mismatch(file, copy) != -1)) {
                    throw new StudioException("hs.error.sketch_conflict", original.relativize(file).toString());
                }
            }
            for (Path file : files) {
                Path copy = destination.resolve(original.relativize(file));
                if (Files.notExists(copy, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(copy.getParent());
                    Files.copy(file, copy);
                }
            }
        } catch (IOException e) {
            throw new StudioException("hs.error.io", String.valueOf(e.getMessage()));
        }
    }

    private static boolean conventionalSketch(Path source) {
        Path directoryName = source.getParent().getFileName();
        return directoryName != null && source.getFileName().toString().equalsIgnoreCase(directoryName + ".ino");
    }
}
