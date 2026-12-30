package com.hardwarestudio.editor;

import java.util.Arrays;
import java.util.Set;

public final class Highlighter {
    public static final int PLAIN = 0xFFD4D4D4;
    public static final int KEYWORD = 0xFFC586C0;
    public static final int TYPE = 0xFF4EC9B0;
    public static final int CONSTANT = 0xFF4FC1FF;
    public static final int NUMBER = 0xFFB5CEA8;
    public static final int STRING = 0xFFCE9178;
    public static final int COMMENT = 0xFF6A9955;
    public static final int DIRECTIVE = 0xFFDCDCAA;

    private static final Set<String> KEYWORDS = Set.of("if", "else", "for", "while", "do", "switch", "case", "default",
            "break", "continue", "return", "class", "struct", "enum", "public", "private", "protected", "new",
            "delete", "const", "static", "volatile", "constexpr", "namespace", "using", "template", "typedef",
            "sizeof", "this", "virtual", "override");
    private static final Set<String> TYPES = Set.of("void", "int", "long", "short", "char", "float", "double", "bool",
            "boolean", "byte", "word", "unsigned", "signed", "size_t", "auto", "String", "uint8_t", "uint16_t",
            "uint32_t", "uint64_t", "int8_t", "int16_t", "int32_t", "int64_t");
    private static final Set<String> CONSTANTS = Set.of("HIGH", "LOW", "INPUT", "OUTPUT", "INPUT_PULLUP",
            "LED_BUILTIN", "true", "false", "nullptr", "NULL");

    private Highlighter() {
    }

    public static boolean highlight(String line, boolean inComment, int[] colors) {
        Arrays.fill(colors, PLAIN);
        int i = 0;
        int length = line.length();
        boolean directive = !inComment && line.stripLeading().startsWith("#");
        while (i < length) {
            char c = line.charAt(i);
            if (inComment) {
                int end = line.indexOf("*/", i);
                int stop = end < 0 ? length : end + 2;
                Arrays.fill(colors, i, stop, COMMENT);
                inComment = end < 0;
                i = stop;
            } else if (line.startsWith("//", i)) {
                Arrays.fill(colors, i, length, COMMENT);
                break;
            } else if (line.startsWith("/*", i)) {
                Arrays.fill(colors, i, i + 2, COMMENT);
                inComment = true;
                i += 2;
            } else if (c == '"' || c == '\'') {
                int stop = i + 1;
                while (stop < length && line.charAt(stop) != c) {
                    stop += line.charAt(stop) == '\\' ? 2 : 1;
                }
                stop = Math.min(length, stop + 1);
                Arrays.fill(colors, i, stop, STRING);
                i = stop;
            } else if (Character.isLetterOrDigit(c) || c == '_') {
                int stop = i + 1;
                while (stop < length && (Character.isLetterOrDigit(line.charAt(stop)) || line.charAt(stop) == '_')) {
                    stop++;
                }
                String word = line.substring(i, stop);
                int color = Character.isDigit(c) ? NUMBER
                        : KEYWORDS.contains(word) ? KEYWORD
                        : TYPES.contains(word) ? TYPE
                        : CONSTANTS.contains(word) ? CONSTANT
                        : directive ? DIRECTIVE : PLAIN;
                Arrays.fill(colors, i, stop, color);
                i = stop;
            } else {
                if (directive) {
                    colors[i] = DIRECTIVE;
                }
                i++;
            }
        }
        return inComment;
    }
}
