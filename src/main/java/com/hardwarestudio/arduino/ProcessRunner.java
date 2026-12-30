package com.hardwarestudio.arduino;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

public final class ProcessRunner {
    private Process process;
    private volatile boolean cancelled;

    public int run(List<String> command, long timeoutSeconds, BiConsumer<String, Boolean> onLine)
            throws IOException, InterruptedException {
        Process started;
        synchronized (this) {
            if (cancelled) {
                return -1;
            }
            started = new ProcessBuilder(command).start();
            process = started;
        }
        try {
            started.getOutputStream().close();
            Thread out = pump(started.getInputStream(), false, onLine);
            Thread err = pump(started.getErrorStream(), true, onLine);
            if (timeoutSeconds > 0 && !started.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                throw new IOException("timeout");
            }
            int code = started.waitFor();
            out.join(5000);
            err.join(5000);
            if (out.isAlive() || err.isAlive()) {
                throw new IOException("process output did not close");
            }
            return code;
        } catch (IOException | InterruptedException e) {
            kill(started);
            throw e;
        } finally {
            synchronized (this) {
                if (process == started) {
                    process = null;
                }
            }
        }
    }

    public void cancel() {
        Process active;
        synchronized (this) {
            cancelled = true;
            active = process;
        }
        if (active != null) {
            kill(active);
        }
    }

    public boolean isCancelled() {
        return cancelled;
    }

    private static void kill(Process target) {
        target.descendants().forEach(ProcessHandle::destroyForcibly);
        target.destroyForcibly();
    }

    private static Thread pump(InputStream stream, boolean error, BiConsumer<String, Boolean> onLine) {
        Thread thread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    onLine.accept(line, error);
                }
            } catch (IOException ignored) {
                onLine.accept("", error);
            }
        }, "hardwarestudio-output");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }
}
