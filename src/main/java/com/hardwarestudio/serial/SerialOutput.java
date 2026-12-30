package com.hardwarestudio.serial;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class SerialOutput {
    static final int READ_SIZE = 4096;
    private static final int MAX_LINES = 1000;
    private static final int MAX_LINE_LENGTH = 1024;

    public record Line(Instant time, String text) {
    }

    public record Snapshot(long revision, List<Line> lines) {
    }

    private final Deque<Line> lines = new ArrayDeque<>();
    private final StringBuilder current = new StringBuilder();
    private final ByteBuffer input = ByteBuffer.allocate(READ_SIZE + 4);
    private final CharBuffer decoded = CharBuffer.allocate(input.capacity());
    private final CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
    private long revision;
    private Instant lineTime;
    private boolean previousCr;

    synchronized void receive(byte[] bytes, int count) {
        input.put(bytes, 0, count);
        decode(false);
    }

    synchronized void finish() {
        decode(true);
        decoder.reset();
        input.clear();
        if (!current.isEmpty()) {
            finishLine(Instant.now());
            revision++;
        }
        previousCr = false;
    }

    private void decode(boolean ending) {
        input.flip();
        decoded.clear();
        decoder.decode(input, decoded, ending);
        if (ending) {
            decoder.flush(decoded);
        }
        input.compact();
        decoded.flip();
        if (decoded.hasRemaining()) {
            Instant time = Instant.now();
            while (decoded.hasRemaining()) {
                char character = decoded.get();
                if (character == '\r' || character == '\n') {
                    if (character == '\r' || !previousCr) {
                        finishLine(time);
                    }
                } else if (character == '\t' || !Character.isISOControl(character)) {
                    if (current.length() >= MAX_LINE_LENGTH && !Character.isLowSurrogate(character)) {
                        finishLine(time);
                    }
                    if (lineTime == null) {
                        lineTime = time;
                    }
                    current.append(character);
                }
                previousCr = character == '\r';
            }
            revision++;
        }
    }

    private void finishLine(Instant time) {
        lines.addLast(new Line(lineTime == null ? time : lineTime, current.toString()));
        if (lines.size() > MAX_LINES) {
            lines.removeFirst();
        }
        current.setLength(0);
        lineTime = null;
    }

    public synchronized Snapshot snapshotAfter(long previousRevision) {
        if (previousRevision == revision) {
            return null;
        }
        List<Line> snapshot = new ArrayList<>(lines);
        if (!current.isEmpty()) {
            snapshot.add(new Line(lineTime, current.toString()));
        }
        return new Snapshot(revision, List.copyOf(snapshot));
    }

    public synchronized void clear() {
        lines.clear();
        current.setLength(0);
        lineTime = null;
        revision++;
    }
}
