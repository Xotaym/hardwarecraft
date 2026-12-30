package com.hardwarestudio.serial;

import com.fazecast.jSerialComm.SerialPort;
import com.hardwarestudio.arduino.StudioException;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SerialMonitor implements AutoCloseable {
    public enum State {
        DISCONNECTED, CONNECTING, CONNECTED, DISCONNECTING, FAILED
    }

    public record Status(State state, StudioException error) {
    }

    private static final class Session {
        final String address;
        final int baud;
        final ArrayBlockingQueue<byte[]> outgoing = new ArrayBlockingQueue<>(64);
        final CompletableFuture<Void> released = new CompletableFuture<>();
        volatile boolean stopping;

        Session(String address, int baud) {
            this.address = address;
            this.baud = baud;
        }
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hardwarestudio-serial");
        thread.setDaemon(true);
        return thread;
    });
    private final SerialOutput output = new SerialOutput();
    private final Path captureDirectory;
    private volatile Status status = new Status(State.DISCONNECTED, null);
    private volatile Path capture;
    private CompletableFuture<Void> release = CompletableFuture.completedFuture(null);
    private Session session;
    private StudioException closeError;
    private boolean closed;

    public SerialMonitor() {
        this(null);
    }

    public SerialMonitor(Path captureDirectory) {
        this.captureDirectory = captureDirectory;
    }

    public static int parseBaud(String value) {
        try {
            int baud = Integer.parseInt(value.strip());
            if (baud > 0) {
                return baud;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new StudioException("hs.serial.error.baud");
    }

    public synchronized void connect(String address, int baud) {
        if (closed || session != null) {
            return;
        }
        if (closeError != null) {
            throw closeError;
        }
        if (address.isBlank()) {
            throw new StudioException("hs.serial.error.port");
        }
        if (baud <= 0) {
            throw new StudioException("hs.serial.error.baud");
        }
        Session next = new Session(address, baud);
        session = next;
        release = next.released;
        status = new Status(State.CONNECTING, null);
        worker.execute(() -> communicate(next));
    }

    public synchronized CompletableFuture<Void> disconnect() {
        if (session == null) {
            return release;
        }
        session.stopping = true;
        status = new Status(State.DISCONNECTING, null);
        return session.released;
    }

    public synchronized void send(String text) {
        send(text, false);
    }

    public synchronized void send(String text, boolean crlf) {
        if (session == null || status.state() != State.CONNECTED) {
            throw new StudioException("hs.serial.error.not_connected");
        }
        if (!session.outgoing.offer((text + (crlf ? "\r\n" : "\n")).getBytes(StandardCharsets.UTF_8))) {
            throw new StudioException("hs.serial.error.queue");
        }
    }

    public Status status() {
        return status;
    }

    public SerialOutput output() {
        return output;
    }

    public Path capture() {
        return capture;
    }

    private void communicate(Session active) {
        SerialPort port = null;
        boolean opened = false;
        StudioException failure = null;
        StudioException releaseFailure = null;
        try {
            if (active.stopping) {
                return;
            }
            try {
                port = SerialPort.getCommPort(active.address);
            } catch (IllegalArgumentException e) {
                throw new StudioException("hs.serial.error.open", active.address);
            }
            port.setComPortParameters(active.baud, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
            port.setFlowControl(SerialPort.FLOW_CONTROL_DISABLED);
            port.setComPortTimeouts(SerialPort.TIMEOUT_NONBLOCKING, 0, 0);
            port.clearDTR();
            port.clearRTS();
            if (!port.openPort()) {
                throw new StudioException("hs.serial.error.open", active.address);
            }
            opened = true;
            try (OutputStream log = openCapture()) {
                output.clear();
                synchronized (this) {
                    if (!active.stopping) {
                        status = new Status(State.CONNECTED, null);
                    }
                }
                transfer(active, port, log);
            } catch (IOException e) {
                capture = null;
            }
        } catch (StudioException e) {
            failure = e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException | LinkageError e) {
            failure = new StudioException("hs.serial.error.driver", String.valueOf(e.getMessage()));
        } finally {
            if (opened) {
                try {
                    if (!port.closePort()) {
                        releaseFailure = new StudioException("hs.serial.error.close", active.address);
                    }
                } catch (RuntimeException | LinkageError e) {
                    releaseFailure = new StudioException("hs.serial.error.close", active.address);
                }
            }
            output.finish();
            StudioException error = active.stopping ? null : failure;
            if (releaseFailure != null) {
                error = releaseFailure;
            }
            synchronized (this) {
                closeError = releaseFailure;
                session = null;
                status = new Status(error == null ? State.DISCONNECTED : State.FAILED, error);
            }
            if (releaseFailure == null) {
                active.released.complete(null);
            } else {
                active.released.completeExceptionally(releaseFailure);
            }
        }
    }

    private OutputStream openCapture() {
        capture = null;
        if (captureDirectory != null) {
            try {
                Files.createDirectories(captureDirectory);
                Path log = Files.createTempFile(captureDirectory, "session-", ".log");
                OutputStream stream = Files.newOutputStream(log);
                capture = log;
                return stream;
            } catch (IOException ignored) {
            }
        }
        return OutputStream.nullOutputStream();
    }

    private void transfer(Session active, SerialPort port, OutputStream log) throws InterruptedException {
        byte[] incoming = new byte[SerialOutput.READ_SIZE];
        byte[] pending = null;
        int sent = 0;
        while (!active.stopping) {
            if (pending == null) {
                pending = active.outgoing.poll();
                sent = 0;
            }
            int written = 0;
            if (pending != null) {
                written = port.writeBytes(pending, pending.length - sent, sent);
                if (written < 0) {
                    throw new StudioException("hs.serial.error.lost", active.address);
                }
                sent += written;
                if (sent == pending.length) {
                    pending = null;
                }
            }
            int available = port.bytesAvailable();
            if (available < 0) {
                throw new StudioException("hs.serial.error.lost", active.address);
            }
            int received = available == 0 ? 0 : port.readBytes(incoming, Math.min(available, incoming.length));
            if (received < 0) {
                throw new StudioException("hs.serial.error.lost", active.address);
            }
            if (received > 0) {
                if (capture != null) {
                    try {
                        log.write(incoming, 0, received);
                    } catch (IOException e) {
                        capture = null;
                    }
                }
                output.receive(incoming, received);
            } else if (written == 0) {
                Thread.sleep(15);
            }
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        disconnect();
        worker.shutdown();
    }
}
