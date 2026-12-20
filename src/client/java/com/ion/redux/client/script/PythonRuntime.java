package com.ion.redux.client.script;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;

public final class PythonRuntime {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String RUNTIME_RESOURCE = "/assets/redux/scripts/redux_runtime.py";
    private static final List<String[]> CANDIDATE_COMMANDS = List.of(
            new String[]{"python3"},
            new String[]{"python"},
            new String[]{"py", "-3"}
    );

    private final Path runtimeDir;
    private final AtomicLong nextId = new AtomicLong(1L);
    private final ConcurrentHashMap<Long, CompletableFuture<JsonObject>> pending = new ConcurrentHashMap<>();

    private volatile @Nullable Process process;
    private volatile @Nullable BufferedWriter writer;
    private volatile @Nullable Thread readerThread;
    private volatile @Nullable Thread stderrThread;
    private volatile @Nullable String pythonVersion;
    private volatile @Nullable String lastError;
    private volatile boolean unavailable;
    private volatile int consecutiveTimeouts;
    private volatile long lastFailureNanos;

    public PythonRuntime(Path scriptsDir) {
        this.runtimeDir = scriptsDir.resolve(".runtime");
    }

    public boolean isRunning() {
        Process p = process;
        return p != null && p.isAlive() && writer != null;
    }

    public @Nullable String pythonVersion() {
        return pythonVersion;
    }

    public @Nullable String lastError() {
        return lastError;
    }

    public boolean isUnavailable() {
        return unavailable;
    }

    public synchronized boolean ensureStarted() {
        if (isRunning()) {
            return true;
        }
        long now = System.nanoTime();
        if (unavailable && now - lastFailureNanos < 5_000_000_000L) {
            return false;
        }
        stop();
        try {
            Path runtimeScript = extractRuntimeScript();
            String[] pythonCmd = detectPythonCommand();
            if (pythonCmd == null) {
                unavailable = true;
                lastFailureNanos = now;
                lastError = "Python 3 не найден в PATH (установите python3)";
                return false;
            }

            ProcessBuilder pb = buildProcessBuilder(pythonCmd, runtimeScript);
            pb.redirectErrorStream(false);
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            pb.environment().put("PYTHONUTF8", "1");

            Process p = pb.start();
            this.process = p;
            this.writer = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
            this.pending.clear();
            this.consecutiveTimeouts = 0;

            Thread outReader = new Thread(() -> readLoop(p), "Redux-Python-Stdout");
            outReader.setDaemon(true);
            outReader.start();
            this.readerThread = outReader;

            Thread errReader = new Thread(() -> drainStderr(p), "Redux-Python-Stderr");
            errReader.setDaemon(true);
            errReader.start();
            this.stderrThread = errReader;

            JsonObject ping = new JsonObject();
            ping.addProperty("op", "ping");
            JsonObject resp = send(ping, 2500L);
            if (resp != null && resp.has("ok") && resp.get("ok").getAsBoolean()) {
                this.pythonVersion = resp.has("version") ? resp.get("version").getAsString() : "3.x";
                this.unavailable = false;
                this.lastError = null;
                return true;
            }

            lastError = "Не удалось запустить Python runtime";
            unavailable = true;
            lastFailureNanos = now;
            stop();
            return false;
        } catch (Exception e) {
            unavailable = true;
            lastFailureNanos = now;
            lastError = "Ошибка запуска Python: " + e.getMessage();
            stop();
            return false;
        }
    }

    public @Nullable JsonObject send(JsonObject request, long timeoutMs) {
        BufferedWriter w = writer;
        Process p = process;
        if (w == null || p == null || !p.isAlive()) {
            return null;
        }
        long id = nextId.getAndIncrement();
        request.addProperty("id", id);
        CompletableFuture<JsonObject> future = new CompletableFuture<>();
        pending.put(id, future);
        try {
            String line = GSON.toJson(request);
            synchronized (this) {
                if (writer == null || process == null || !process.isAlive()) {
                    pending.remove(id);
                    return null;
                }
                writer.write(line);
                writer.write('\n');
                writer.flush();
            }
            JsonObject resp = future.get(timeoutMs, TimeUnit.MILLISECONDS);
            consecutiveTimeouts = 0;
            return resp;
        } catch (TimeoutException e) {
            pending.remove(id);
            consecutiveTimeouts++;
            if (consecutiveTimeouts >= 8) {
                lastError = "Python скрипт завис — процесс перезапущен";
                stop();
            }
            return null;
        } catch (Exception e) {
            pending.remove(id);
            return null;
        }
    }

    public void probeAsync() {
        Thread t = new Thread(this::ensureStarted, "Redux-Python-Probe");
        t.setDaemon(true);
        t.start();
    }

    public synchronized void stop() {
        Process p = process;
        process = null;
        BufferedWriter w = writer;
        writer = null;
        readerThread = null;
        stderrThread = null;
        if (w != null) {
            try {
                w.close();
            } catch (IOException ignored) {
            }
        }
        if (p != null) {
            p.destroyForcibly();
        }
        for (CompletableFuture<JsonObject> f : pending.values()) {
            f.cancel(true);
        }
        pending.clear();
        consecutiveTimeouts = 0;
    }

    private void readLoop(Process p) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    continue;
                }
                try {
                    JsonElement el = JsonParser.parseString(line);
                    if (!el.isJsonObject()) {
                        continue;
                    }
                    JsonObject obj = el.getAsJsonObject();
                    if (obj.has("id") && obj.get("id").isJsonPrimitive()) {
                        long id = obj.get("id").getAsLong();
                        CompletableFuture<JsonObject> f = pending.remove(id);
                        if (f != null) {
                            f.complete(obj);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (process == p) {
                for (CompletableFuture<JsonObject> f : pending.values()) {
                    f.completeExceptionally(new IOException("Python process exited"));
                }
                pending.clear();
            }
        }
    }

    private void drainStderr(Process p) {
        try (BufferedReader err = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = err.readLine()) != null) {
                if (!line.isBlank()) {
                    lastError = line;
                }
            }
        } catch (IOException ignored) {
        }
    }

    private Path extractRuntimeScript() throws IOException {
        Files.createDirectories(runtimeDir);
        Path target = runtimeDir.resolve("redux_runtime.py");
        try (InputStream in = PythonRuntime.class.getResourceAsStream(RUNTIME_RESOURCE)) {
            if (in == null) {
                throw new IOException("Missing resource: " + RUNTIME_RESOURCE);
            }
            byte[] bytes = in.readAllBytes();
            Files.write(target, bytes);
        }
        return target;
    }

    private static @Nullable String[] detectPythonCommand() {
        for (String[] candidate : CANDIDATE_COMMANDS) {
            try {
                String[] test = new String[candidate.length + 1];
                System.arraycopy(candidate, 0, test, 0, candidate.length);
                test[candidate.length] = "--version";
                ProcessBuilder pb = new ProcessBuilder(test);
                pb.redirectErrorStream(true);
                Process p = pb.start();
                boolean finished = p.waitFor(2500L, TimeUnit.MILLISECONDS);
                if (!finished) {
                    p.destroyForcibly();
                    continue;
                }
                if (p.exitValue() == 0) {
                    String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                    if (out.contains("Python 3")) {
                        return candidate;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static ProcessBuilder buildProcessBuilder(String[] pythonCmd, Path scriptPath) {
        String[] full = new String[pythonCmd.length + 2];
        System.arraycopy(pythonCmd, 0, full, 0, pythonCmd.length);
        full[pythonCmd.length] = "-u";
        full[pythonCmd.length + 1] = scriptPath.toAbsolutePath().toString();
        return new ProcessBuilder(full);
    }
}
