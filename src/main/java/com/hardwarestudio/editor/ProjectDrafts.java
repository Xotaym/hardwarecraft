package com.hardwarestudio.editor;

import com.hardwarestudio.arduino.StudioException;
import com.hardwarestudio.arduino.SketchSettings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

public final class ProjectDrafts {
    public record SavedFile(String text, String baseline) {
    }

    private record File(TextDocument document, String baseline) {
        boolean dirty() {
            return !Objects.equals(document.text(), baseline);
        }
    }

    private final Map<String, File> opened = new LinkedHashMap<>();

    public void restore(Map<String, SavedFile> files) {
        if (files != null) {
            files.forEach((name, file) -> {
                if (name != null && file != null && file.text() != null) {
                    opened.put(name, new File(new TextDocument(file.text()), file.baseline()));
                }
            });
        }
    }

    public List<String> names(Path source) {
        var names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        names.addAll(SketchStore.projectFiles(source));
        names.addAll(opened.keySet());
        return List.copyOf(names);
    }

    public TextDocument open(Path source, String name) {
        File existing = opened.get(name);
        if (existing != null) {
            return existing.document();
        }
        if (source == null || !SketchStore.projectFiles(source).contains(name)) {
            throw new StudioException("hs.project.error.missing", name);
        }
        String text = SketchStore.read(SketchStore.projectFile(source, name));
        TextDocument document = new TextDocument(text);
        opened.put(name, new File(document, text));
        return document;
    }

    public void create(Path target, Path source, String name) {
        Path file = SketchStore.projectFile(target, name);
        if (Files.exists(file) || names(source).stream().anyMatch(name::equalsIgnoreCase)) {
            throw new StudioException("hs.project.error.exists", name);
        }
        opened.put(name, new File(new TextDocument(""), null));
    }

    public boolean dirty() {
        return opened.values().stream().anyMatch(File::dirty);
    }

    public Map<String, SavedFile> drafts() {
        Map<String, SavedFile> drafts = new LinkedHashMap<>();
        opened.forEach((name, file) -> {
            if (file.dirty()) {
                drafts.put(name, new SavedFile(file.document().text(), file.baseline()));
            }
        });
        return drafts;
    }

    public Map<String, String> changes() {
        Map<String, String> changes = new LinkedHashMap<>();
        drafts().forEach((name, file) -> changes.put(name, file.text()));
        return Map.copyOf(changes);
    }

    public void save(Path source, Path target) {
        Map<String, SavedFile> changes = drafts();
        for (var entry : changes.entrySet()) {
            String name = entry.getKey();
            SavedFile edit = entry.getValue();
            checkConflict(SketchStore.projectFile(target, name), name, edit);
            if (source != null && edit.baseline() != null) {
                checkConflict(SketchStore.projectFile(source, name), name, edit);
            }
        }
        var overrides = new HashSet<>(changes.keySet());
        if (Files.exists(target.resolveSibling(SketchSettings.FILE_NAME))) {
            overrides.add(SketchSettings.FILE_NAME);
        }
        SketchStore.copyProjectFiles(source, target, overrides);
        for (var entry : changes.entrySet()) {
            SketchStore.write(SketchStore.projectFile(target, entry.getKey()), entry.getValue().text());
        }
    }

    private static void checkConflict(Path path, String name, SavedFile edit) {
        if (Files.exists(path)) {
            String contents = SketchStore.read(path);
            if (!contents.equals(edit.baseline()) && !contents.equals(edit.text())) {
                throw new StudioException("hs.error.sketch_conflict", name);
            }
        }
    }

    public void markSaved() {
        opened.replaceAll((name, file) -> new File(file.document(), file.document().text()));
    }

    public void clear() {
        opened.clear();
    }
}
