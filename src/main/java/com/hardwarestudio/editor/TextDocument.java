package com.hardwarestudio.editor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

public final class TextDocument {
    private static final int HISTORY = 100;
    private static final String INDENT = "  ";
    private static final Pattern LINE_BREAK = Pattern.compile("\\r\\n|\\r|\\n");

    private record Change(String removed, int startLine, int startColumn, int endLine, int endColumn,
                          int cursorLine, int cursorColumn) {
    }

    private final List<String> lines = new ArrayList<>();
    private final List<String> breaks = new ArrayList<>();
    private final Deque<Change> history = new ArrayDeque<>();
    private int line;
    private int column;
    private int anchorLine;
    private int anchorColumn;
    private int revision;
    private String cachedText;

    public TextDocument(String text) {
        load(text);
    }

    public void load(String text) {
        history.clear();
        lines.clear();
        breaks.clear();
        lines.add("");
        line = column = anchorLine = anchorColumn = 0;
        replaceSelection(text);
        moveTo(0, 0, false);
        cachedText = text;
    }

    public String text() {
        if (cachedText == null) {
            int lastLine = lines.size() - 1;
            cachedText = slice(0, 0, lastLine, lines.get(lastLine).length());
        }
        return cachedText;
    }

    public int revision() {
        return revision;
    }

    public int lineCount() {
        return lines.size();
    }

    public String line(int index) {
        return lines.get(index);
    }

    public int cursorLine() {
        return line;
    }

    public int cursorColumn() {
        return column;
    }

    public boolean hasSelection() {
        return line != anchorLine || column != anchorColumn;
    }

    public int[] selection() {
        boolean forward = anchorLine < line || anchorLine == line && anchorColumn <= column;
        return forward
                ? new int[]{anchorLine, anchorColumn, line, column}
                : new int[]{line, column, anchorLine, anchorColumn};
    }

    public void moveTo(int newLine, int newColumn, boolean select) {
        line = Math.max(0, Math.min(newLine, lines.size() - 1));
        column = Math.max(0, Math.min(newColumn, lines.get(line).length()));
        if (!select) {
            anchorLine = line;
            anchorColumn = column;
        }
    }

    public void left(boolean select) {
        if (column > 0) {
            moveTo(line, column - 1, select);
        } else if (line > 0) {
            moveTo(line - 1, lines.get(line - 1).length(), select);
        } else {
            moveTo(0, 0, select);
        }
    }

    public void right(boolean select) {
        if (column < lines.get(line).length()) {
            moveTo(line, column + 1, select);
        } else if (line < lines.size() - 1) {
            moveTo(line + 1, 0, select);
        } else {
            moveTo(line, column, select);
        }
    }

    public void home(boolean select) {
        int indent = 0;
        String current = lines.get(line);
        while (indent < current.length() && isIndent(current.charAt(indent))) {
            indent++;
        }
        moveTo(line, column == indent ? 0 : indent, select);
    }

    public void end(boolean select) {
        moveTo(line, lines.get(line).length(), select);
    }

    public void selectAll() {
        anchorLine = 0;
        anchorColumn = 0;
        line = lines.size() - 1;
        column = lines.get(line).length();
    }

    public String selectedText() {
        int[] s = selection();
        return slice(s[0], s[1], s[2], s[3]);
    }

    private String slice(int startLine, int startColumn, int endLine, int endColumn) {
        if (startLine == endLine) {
            return lines.get(startLine).substring(startColumn, endColumn);
        }
        StringBuilder result = new StringBuilder(lines.get(startLine).substring(startColumn));
        for (int i = startLine + 1; i < endLine; i++) {
            result.append(breaks.get(i - 1)).append(lines.get(i));
        }
        return result.append(breaks.get(endLine - 1)).append(lines.get(endLine), 0, endColumn).toString();
    }

    public void insert(String value) {
        edit(value, line, column);
    }

    private void edit(String value, int cursorLine, int cursorColumn) {
        if (value.isEmpty() && !hasSelection()) {
            return;
        }
        int[] selection = selection();
        String removed = slice(selection[0], selection[1], selection[2], selection[3]);
        replaceSelection(value);
        history.addLast(new Change(removed, selection[0], selection[1], line, column, cursorLine, cursorColumn));
        if (history.size() > HISTORY) {
            history.removeFirst();
        }
    }

    private void replaceSelection(String value) {
        deleteSelection();
        String current = lines.get(line);
        String head = current.substring(0, column);
        String tail = current.substring(column);
        var matcher = LINE_BREAK.matcher(value);
        if (!matcher.find()) {
            lines.set(line, head + value + tail);
            column += value.length();
            collapse();
            return;
        }
        List<String> insertedLines = new ArrayList<>();
        List<String> insertedBreaks = new ArrayList<>();
        int start = 0;
        String prefix = head;
        do {
            insertedLines.add(prefix + value.substring(start, matcher.start()));
            insertedBreaks.add(matcher.group());
            prefix = "";
            start = matcher.end();
        } while (matcher.find());
        String last = value.substring(start);
        column = last.length();
        insertedLines.add(last + tail);
        lines.set(line, insertedLines.get(0));
        lines.addAll(line + 1, insertedLines.subList(1, insertedLines.size()));
        breaks.addAll(line, insertedBreaks);
        line += insertedBreaks.size();
        collapse();
    }

    public void newLine() {
        String before = lines.get(line).substring(0, column);
        int indent = 0;
        while (indent < before.length() && isIndent(before.charAt(indent))) {
            indent++;
        }
        String padding = before.substring(0, indent) + (before.stripTrailing().endsWith("{") ? INDENT : "");
        String separator = breaks.isEmpty() ? "\n" : breaks.get(Math.min(line, breaks.size() - 1));
        insert(separator + padding);
    }

    public void indent() {
        insert(INDENT);
    }

    public void backspace() {
        int oldLine = line;
        int oldColumn = column;
        if (!hasSelection()) {
            left(true);
        }
        edit("", oldLine, oldColumn);
    }

    public void delete() {
        int oldLine = line;
        int oldColumn = column;
        if (!hasSelection()) {
            right(true);
        }
        edit("", oldLine, oldColumn);
    }

    public void eraseSelection() {
        edit("", line, column);
    }

    public void clear() {
        int oldLine = line;
        int oldColumn = column;
        selectAll();
        edit("", oldLine, oldColumn);
    }

    public void undo() {
        Change change = history.pollLast();
        if (change != null) {
            moveTo(change.startLine(), change.startColumn(), false);
            moveTo(change.endLine(), change.endColumn(), true);
            replaceSelection(change.removed());
            moveTo(change.cursorLine(), change.cursorColumn(), false);
        }
    }

    private void deleteSelection() {
        if (!hasSelection()) {
            return;
        }
        int[] s = selection();
        String joined = lines.get(s[0]).substring(0, s[1]) + lines.get(s[2]).substring(s[3]);
        lines.subList(s[0] + 1, s[2] + 1).clear();
        breaks.subList(s[0], s[2]).clear();
        lines.set(s[0], joined);
        line = s[0];
        column = s[1];
    }

    private void collapse() {
        anchorLine = line;
        anchorColumn = column;
        cachedText = null;
        revision++;
    }

    private static boolean isIndent(char character) {
        return character == ' ' || character == '\t';
    }

}
