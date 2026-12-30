package com.hardwarestudio.arduino;

import com.hardwarestudio.editor.SketchStore;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

public record SketchSettings(String fqbn, String port, Integer baud) {
    public static final String FILE_NAME = "sketch.yaml";
    private static final String FQBN = "default_fqbn";
    private static final String PORT = "default_port";
    private static final String PROTOCOL = "default_protocol";
    private static final String PORT_CONFIG = "default_port_config";
    private static final String BAUD = "baudrate";
    private static final String PROFILES = "profiles";
    private static final String DEFAULT_PROFILE = "default_profile";
    private static final Set<String> STAGED_DEFAULTS = Set.of(FQBN, PORT, PROTOCOL, PORT_CONFIG);
    private static final Set<String> PROFILE_TRANSPORT = Set.of("port", "protocol", "port_config");

    public static boolean exists(Path sketch) {
        return hasSketchFolder(sketch) && Files.exists(sketch.resolveSibling(FILE_NAME));
    }

    public static SketchSettings read(Path sketch) {
        if (!exists(sketch)) {
            return null;
        }
        Path file = sketch.resolveSibling(FILE_NAME);
        MappingNode root = load(file, yaml());
        MappingNode profile = activeProfile(root);
        String fqbn = fallback(text(root, FQBN), text(profile, "fqbn"));
        String port = fallback(text(root, PORT), text(profile, "port"));
        String protocol = fallback(text(root, PROTOCOL), text(profile, "protocol"));
        MappingNode monitor = mapping(value(root, PORT_CONFIG), PORT_CONFIG);
        MappingNode profileMonitor = mapping(value(profile, "port_config"), "port_config");
        if (fqbn == null && port == null && monitor == null) {
            return null;
        }
        boolean serial = protocol == null || protocol.isBlank() || protocol.equals("serial");
        return new SketchSettings(fqbn, serial ? port : "",
                serial ? positiveInt(fallback(text(monitor, BAUD), text(profileMonitor, BAUD))) : null);
    }

    public void write(Path sketch) {
        if (!hasSketchFolder(sketch)) {
            return;
        }
        Path file = sketch.resolveSibling(FILE_NAME);
        Yaml yaml = yaml();
        MappingNode root = load(file, yaml);
        boolean changed = fqbn != null && !fqbn.isBlank() && replaceText(root, FQBN, fqbn);
        if (port != null && !port.isBlank()) {
            changed |= replaceText(root, PORT, port);
            changed |= replaceText(root, PROTOCOL, "serial");
        }
        String protocol = fallback(text(root, PROTOCOL), text(activeProfile(root), "protocol"));
        if (baud != null && (protocol == null || protocol.isBlank() || protocol.equals("serial"))) {
            MappingNode existing = mapping(value(root, PORT_CONFIG), PORT_CONFIG);
            if (existing == null || !Integer.toString(baud).equals(text(existing, BAUD))) {
                MappingNode monitor = existing == null ? emptyMapping() : copy(existing);
                replace(monitor, BAUD, scalar(Tag.INT, Integer.toString(baud)));
                replace(root, PORT_CONFIG, monitor);
                changed = true;
            }
        }
        if (changed) {
            save(file, root, yaml);
        }
    }

    public static void prepareBuild(Path stagedSketch) throws IOException {
        Path file = stagedSketch.resolveSibling(FILE_NAME);
        if (!Files.exists(file)) {
            return;
        }
        Yaml yaml = yaml();
        MappingNode root = load(file, yaml);
        boolean changed = root.getValue().removeIf(entry -> STAGED_DEFAULTS.contains(scalarText(entry.getKeyNode())));
        MappingNode profile = activeProfile(root);
        if (profile != null) {
            MappingNode stagedProfile = copy(profile);
            if (stagedProfile.getValue().removeIf(entry -> PROFILE_TRANSPORT.contains(scalarText(entry.getKeyNode())))) {
                MappingNode profiles = copy(mapping(value(root, PROFILES), PROFILES));
                replace(profiles, text(root, DEFAULT_PROFILE), stagedProfile);
                replace(root, PROFILES, profiles);
                changed = true;
            }
        }
        if (root.getValue().isEmpty()) {
            Files.delete(file);
        } else if (changed) {
            save(file, root, yaml);
        }
    }

    private static boolean hasSketchFolder(Path sketch) {
        if (sketch == null || !Files.isRegularFile(sketch)) {
            return false;
        }
        Path name = sketch.getParent() == null ? null : sketch.getParent().getFileName();
        return name != null && sketch.getFileName().toString().equalsIgnoreCase(name + ".ino");
    }

    private static MappingNode load(Path file, Yaml yaml) {
        if (!Files.exists(file)) {
            return emptyMapping();
        }
        try {
            Node document = yaml.compose(new StringReader(Files.readString(file)));
            MappingNode parsed = mapping(document, FILE_NAME);
            if (parsed == null) {
                return emptyMapping();
            }
            MappingNode mutable = Tag.COMMENT.equals(parsed.getTag()) ? emptyMapping() : copy(parsed);
            preserveComments(parsed, mutable);
            return mutable;
        } catch (IOException | YAMLException e) {
            throw new StudioException("hs.error.sketch_settings", String.valueOf(e.getMessage()));
        }
    }

    private static MappingNode mapping(Node node, String name) {
        if (node == null || Tag.NULL.equals(node.getTag())) {
            return null;
        }
        if (!(node instanceof MappingNode map)) {
            throw new StudioException("hs.error.sketch_settings", name);
        }
        Set<String> keys = new HashSet<>();
        for (NodeTuple entry : map.getValue()) {
            String key = scalarText(entry.getKeyNode());
            if (key == null || !keys.add(key)) {
                throw new StudioException("hs.error.sketch_settings", name);
            }
        }
        return map;
    }

    private static Yaml yaml() {
        LoaderOptions loader = new LoaderOptions();
        loader.setProcessComments(true);
        DumperOptions dumper = new DumperOptions();
        dumper.setProcessComments(true);
        dumper.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        return new Yaml(new SafeConstructor(loader), new Representer(dumper), dumper, loader);
    }

    private static void save(Path file, MappingNode root, Yaml yaml) {
        try {
            StringWriter output = new StringWriter();
            yaml.serialize(root, output);
            SketchStore.writeAtomically(file, output.toString());
        } catch (IOException | YAMLException e) {
            throw new StudioException("hs.error.sketch_settings", String.valueOf(e.getMessage()));
        }
    }

    private static MappingNode emptyMapping() {
        return new MappingNode(Tag.MAP, new ArrayList<>(), DumperOptions.FlowStyle.BLOCK);
    }

    private static MappingNode copy(MappingNode original) {
        return new MappingNode(original.getTag(), new ArrayList<>(original.getValue()), original.getFlowStyle());
    }

    private static MappingNode activeProfile(MappingNode root) {
        String name = text(root, DEFAULT_PROFILE);
        if (name == null || name.isBlank()) {
            return null;
        }
        MappingNode profiles = mapping(value(root, PROFILES), PROFILES);
        return mapping(value(profiles, name), name);
    }

    private static String fallback(String primary, String alternative) {
        return primary == null || primary.isBlank() ? alternative : primary;
    }

    private static ScalarNode scalar(Tag tag, String text) {
        return new ScalarNode(tag, text, null, null, DumperOptions.ScalarStyle.PLAIN);
    }

    private static String text(MappingNode map, String key) {
        return scalarText(value(map, key));
    }

    private static String scalarText(Node node) {
        return node instanceof ScalarNode scalar && !Tag.NULL.equals(node.getTag()) ? scalar.getValue() : null;
    }

    private static Node value(MappingNode map, String key) {
        if (map == null) {
            return null;
        }
        for (NodeTuple entry : map.getValue()) {
            if (key.equals(scalarText(entry.getKeyNode()))) {
                return entry.getValueNode();
            }
        }
        return null;
    }

    private static boolean replaceText(MappingNode map, String key, String text) {
        if (text.equals(text(map, key))) {
            return false;
        }
        replace(map, key, scalar(Tag.STR, text));
        return true;
    }

    private static void replace(MappingNode map, String key, Node value) {
        var entries = map.getValue().listIterator();
        while (entries.hasNext()) {
            NodeTuple old = entries.next();
            if (key.equals(scalarText(old.getKeyNode()))) {
                preserveComments(old.getValueNode(), value);
                entries.set(new NodeTuple(old.getKeyNode(), value));
                return;
            }
        }
        entries.add(new NodeTuple(scalar(Tag.STR, key), value));
    }

    private static void preserveComments(Node original, Node updated) {
        updated.setBlockComments(original.getBlockComments());
        updated.setInLineComments(original.getInLineComments());
        updated.setEndComments(original.getEndComments());
    }

    private static Integer positiveInt(String value) {
        if (value != null) {
            try {
                int number = Integer.parseInt(value.strip());
                if (number > 0) {
                    return number;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }
}
