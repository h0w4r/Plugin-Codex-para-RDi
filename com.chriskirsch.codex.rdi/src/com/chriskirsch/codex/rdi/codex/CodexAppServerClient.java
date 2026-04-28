package com.chriskirsch.codex.rdi.codex;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.eclipse.jface.preference.IPreferenceStore;

import com.chriskirsch.codex.rdi.preferences.PreferenceConstants;

/**
 * Cliente JSON-RPC/JSONL para `codex app-server`.
 *
 * Cada mensaje se envía como una línea JSON. Las notificaciones del servidor se
 * distribuyen a la UI sin bloquear el hilo SWT.
 */
public class CodexAppServerClient {
    private final IPreferenceStore preferences;
    private final AtomicLong nextId = new AtomicLong(1);
    private final Map<Long, CompletableFuture<Map<String, Object>>> pending = new ConcurrentHashMap<>();
    private final List<CodexEventListener> listeners = new CopyOnWriteArrayList<>();

    private volatile Process process;
    private volatile BufferedWriter writer;
    private volatile Thread readerThread;
    private volatile String threadId;
    private volatile String executable;
    private volatile CodexCliCompatibility.Result compatibility;
    private volatile long startedAtMillis;
    private volatile long lastMessageAtMillis;

    public CodexAppServerClient(IPreferenceStore preferences) {
        this.preferences = Objects.requireNonNull(preferences, "preferences");
    }

    public void addListener(CodexEventListener listener) {
        listeners.add(listener);
    }

    public void removeListener(CodexEventListener listener) {
        listeners.remove(listener);
    }

    public boolean isRunning() {
        Process p = process;
        return p != null && p.isAlive();
    }

    public String getThreadId() {
        return threadId;
    }

    public CodexCliCompatibility.Result getCompatibility() {
        return compatibility;
    }

    /** Arranca app-server e inicializa la conexión si aún no está vivo. */
    public synchronized void start(Path diagnosticsDir) throws Exception {
        if (isRunning()) return;
        executable = CodexCliLocator.resolve(preferences.getString(PreferenceConstants.CODEX_EXECUTABLE));
        compatibility = new CodexCliCompatibility(executable).check(diagnosticsDir);
        if (!compatibility.versionCompatible || !compatibility.protocolCompatible) {
            throw new IllegalStateException("Codex CLI incompatible. " + compatibility.toDisplayString());
        }

        List<String> command = CodexCommandLine.build(executable, "app-server");
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(false);
        process = pb.start();
        startedAtMillis = System.currentTimeMillis();
        lastMessageAtMillis = startedAtMillis;
        writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        startReaders(process);
        initialize();
        notifyStarted();
    }

    private void startReaders(Process p) {
        readerThread = new Thread(() -> readStdout(p), "codex-rdi-app-server-reader");
        readerThread.setDaemon(true);
        readerThread.start();

        Thread stderrThread = new Thread(() -> readStderr(p), "codex-rdi-app-server-stderr");
        stderrThread.setDaemon(true);
        stderrThread.start();
    }

    private void readStdout(Process p) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                handleLine(line);
            }
        } catch (Exception e) {
            notifyError("Error leyendo stdout de codex app-server", e);
        } finally {
            notifyStopped();
        }
    }

    private void readStderr(Process p) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                notifyAppServerStderr(stripAnsi(line));
            }
        } catch (Exception e) {
            notifyError("Error leyendo stderr de codex app-server", e);
        }
    }

    private void handleLine(String line) {
        try {
            lastMessageAtMillis = System.currentTimeMillis();
            Map<String, Object> message = Json.parseObject(line);
            Object id = message.get("id");
            if (id instanceof Number) {
                long longId = ((Number) id).longValue();
                CompletableFuture<Map<String, Object>> future = pending.remove(longId);
                if (future != null) future.complete(message);
                for (CodexEventListener listener : listeners) listener.onResponse(message);
                return;
            }
            String method = asString(message.get("method"));
            @SuppressWarnings("unchecked")
            Map<String, Object> params = message.get("params") instanceof Map ? (Map<String, Object>) message.get("params") : Collections.emptyMap();
            dispatchNotification(method, params, message);
        } catch (Exception e) {
            notifyError("No se pudo parsear mensaje JSON-RPC: " + line, e);
        }
    }

    private void dispatchNotification(String method, Map<String, Object> params, Map<String, Object> raw) {
        for (CodexEventListener listener : listeners) listener.onNotification(method, params, raw);
        if ("thread/started".equals(method)) {
            String id = extractThreadId(params);
            if (id != null && !id.isBlank()) threadId = id;
        }
        if ("item/agentMessage/delta".equals(method)) {
            String delta = firstString(params, "delta", "text");
            if (delta != null) for (CodexEventListener listener : listeners) listener.onAgentTextDelta(delta);
        } else if ("item/plan/delta".equals(method)) {
            String delta = firstString(params, "delta", "text");
            if (delta != null) for (CodexEventListener listener : listeners) listener.onPlanDelta(delta);
        } else if ("turn/diff/updated".equals(method)) {
            String diff = asString(params.get("diff"));
            if (diff != null) for (CodexEventListener listener : listeners) listener.onDiffUpdated(diff);
        } else if ("turn/plan/updated".equals(method)) {
            String planText = formatPlan(params);
            if (!planText.isBlank()) for (CodexEventListener listener : listeners) listener.onPlanDelta(planText);
        } else if ("turn/completed".equals(method)) {
            // El estado final se entrega también como notificación genérica.
        }
    }

    private void initialize() throws Exception {
        Map<String, Object> params = new LinkedHashMap<>();
        Map<String, Object> clientInfo = new LinkedHashMap<>();
        clientInfo.put("name", "codex-rdi");
        clientInfo.put("title", "Codex para IBM RDi");
        clientInfo.put("version", "0.2.0");
        params.put("clientInfo", clientInfo);
        Map<String, Object> capabilities = new LinkedHashMap<>();
        capabilities.put("experimentalApi", Boolean.TRUE);
        params.put("capabilities", capabilities);
        request("initialize", params).get(timeoutMs(), TimeUnit.MILLISECONDS);
        notify("initialized", Collections.emptyMap());
    }

    public synchronized String ensureThread(Path cwd, String model, String mode) throws Exception {
        if (threadId != null) return threadId;
        return createThread(cwd, model, mode);
    }

    /**
     * Fuerza la creación de un thread real en el app-server. Se usa para que el
     * botón "Nuevo thread" no sea solo un reset local invisible para el usuario.
     */
    public synchronized String startNewThread(Path cwd, String model, String mode) throws Exception {
        threadId = null;
        return createThread(cwd, model, mode);
    }

    private String createThread(Path cwd, String model, String mode) throws Exception {
        Map<String, Object> params = new LinkedHashMap<>();
        if (model != null && !model.isBlank()) params.put("model", model);
        if (cwd != null) params.put("cwd", cwd.toString());
        params.put("approvalPolicy", approvalPolicyForMode(mode));
        params.put("sandbox", sandboxModeForThread(mode));
        Map<String, Object> response = request("thread/start", params).get(timeoutMs(), TimeUnit.MILLISECONDS);
        threadId = extractThreadId(response.get("result"));
        if (threadId == null) throw new IllegalStateException("thread/start no devolvió thread.id: " + response);
        return threadId;
    }

    public CompletableFuture<Map<String, Object>> startTurn(String threadId, String text, List<Map<String, Object>> extraInput,
            Path cwd, String model, String effort, String mode) throws IOException {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("threadId", threadId);
        if (cwd != null) params.put("cwd", cwd.toString());
        if (model != null && !model.isBlank()) params.put("model", model);
        if (effort != null && !effort.isBlank()) params.put("effort", effort);
        params.put("approvalPolicy", approvalPolicyForMode(mode));
        params.put("sandboxPolicy", sandboxPolicyForMode(mode));
        List<Map<String, Object>> input = new ArrayList<>();
        Map<String, Object> textItem = new LinkedHashMap<>();
        textItem.put("type", "text");
        textItem.put("text", text == null ? "" : text);
        input.add(textItem);
        if (extraInput != null) input.addAll(extraInput);
        params.put("input", input);
        return request("turn/start", params);
    }

    public CompletableFuture<Map<String, Object>> skillsList(List<Path> cwds) throws IOException {
        Map<String, Object> params = new LinkedHashMap<>();
        List<String> cwdStrings = new ArrayList<>();
        if (cwds != null) {
            for (Path cwd : cwds) cwdStrings.add(cwd.toString());
        }
        params.put("cwds", cwdStrings);
        params.put("forceReload", Boolean.FALSE);
        return request("skills/list", params);
    }

    public CompletableFuture<Map<String, Object>> request(String method, Map<String, Object> params) throws IOException {
        long id = nextId.getAndIncrement();
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("method", method);
        message.put("id", id);
        message.put("params", params == null ? Collections.emptyMap() : params);
        JsonRpcProtocolGuard.validateClientRequest(method, message);
        CompletableFuture<Map<String, Object>> future = new CompletableFuture<>();
        pending.put(id, future);
        send(message);
        return future;
    }

    public void notify(String method, Map<String, Object> params) throws IOException {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("method", method);
        message.put("params", params == null ? Collections.emptyMap() : params);
        JsonRpcProtocolGuard.validateClientNotification(method, message);
        send(message);
    }

    private synchronized void send(Map<String, Object> message) throws IOException {
        if (writer == null) throw new IOException("codex app-server no está iniciado");
        String payload = Json.stringify(message);
        if (preferences.getBoolean(PreferenceConstants.DEBUG_JSON_RPC)) {
            notifyAppServerStderr("JSONRPC_OUT " + redactForDebug(payload));
        }
        writer.write(payload);
        writer.newLine();
        writer.flush();
    }

    public synchronized void resetThread() {
        threadId = null;
    }

    public synchronized void stop() {
        Process p = process;
        process = null;
        threadId = null;
        try {
            if (writer != null) writer.close();
        } catch (Exception ignored) {}
        writer = null;
        if (p != null && p.isAlive()) {
            p.destroy();
            try {
                if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroyForcibly();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                p.destroyForcibly();
            }
        }
        for (CompletableFuture<Map<String, Object>> future : pending.values()) {
            future.completeExceptionally(new IllegalStateException("codex app-server detenido"));
        }
        pending.clear();
        notifyStopped();
    }

    public String healthSummary() {
        Process p = process;
        StringBuilder sb = new StringBuilder();
        sb.append("running=").append(p != null && p.isAlive());
        if (p != null) {
            try { sb.append(", pid=").append(p.pid()); } catch (Throwable ignored) {}
        }
        sb.append(", thread=").append(threadId == null ? "<sin thread>" : threadId);
        if (startedAtMillis > 0) sb.append(", uptimeMs=").append(System.currentTimeMillis() - startedAtMillis);
        if (lastMessageAtMillis > 0) sb.append(", lastMessageAgeMs=").append(System.currentTimeMillis() - lastMessageAtMillis);
        return sb.toString();
    }

    private Map<String, Object> sandboxPolicyForMode(String mode) {
        Map<String, Object> sandbox = new LinkedHashMap<>();
        if ("Agent".equalsIgnoreCase(mode)) {
            String configured = preferences.getString(PreferenceConstants.AGENT_SANDBOX_MODE);
            sandbox.put("type", "read-only".equalsIgnoreCase(configured) ? "readOnly" : "workspaceWrite");
            sandbox.put("networkAccess", preferences.getBoolean(PreferenceConstants.ALLOW_NETWORK_ACCESS));
        } else {
            sandbox.put("type", "readOnly");
            sandbox.put("networkAccess", Boolean.FALSE);
        }
        return sandbox;
    }

    private String sandboxModeForThread(String mode) {
        if ("Agent".equalsIgnoreCase(mode)) {
            String configured = preferences.getString(PreferenceConstants.AGENT_SANDBOX_MODE);
            return configured == null || configured.isBlank() ? "workspace-write" : configured;
        }
        return "read-only";
    }

    private String approvalPolicyForMode(String mode) {
        if ("Agent".equalsIgnoreCase(mode)) {
            String configured = preferences.getString(PreferenceConstants.AGENT_APPROVAL_POLICY);
            return configured == null || configured.isBlank() ? "on-request" : configured;
        }
        return "never";
    }

    private long timeoutMs() {
        int value = preferences.getInt(PreferenceConstants.APP_SERVER_TIMEOUT_MS);
        return value <= 0 ? 30000L : value;
    }

    private static String firstString(Map<String, Object> params, String... keys) {
        for (String key : keys) {
            String value = asString(params.get(key));
            if (value != null) return value;
        }
        return null;
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    @SuppressWarnings("unchecked")
    private static String extractThreadId(Object value) {
        if (!(value instanceof Map<?, ?>)) return null;
        Map<String, Object> map = (Map<String, Object>) value;
        String directThreadId = asString(map.get("threadId"));
        if (directThreadId != null && !directThreadId.isBlank()) return directThreadId;
        Object thread = map.get("thread");
        if (thread instanceof Map<?, ?>) {
            Object id = ((Map<?, ?>) thread).get("id");
            if (id != null && !String.valueOf(id).isBlank()) return String.valueOf(id);
        }
        Object id = map.get("id");
        if (id instanceof String && !((String) id).isBlank()) return (String) id;
        return null;
    }

    private static String stripAnsi(String line) {
        if (line == null) return "";
        return line.replaceAll("\u001B\\[[;\\d]*m", "");
    }

    private static String redactForDebug(String payload) {
        if (payload == null) return "";
        return payload.replaceAll("sk-[A-Za-z0-9_-]+", "sk-REDACTED")
                .replaceAll("(?i)(password|token|secret|api[_-]?key)(\\\\?\"?\\s*[:=]\\s*\\\\?\"?)[^\\\\\"\\s,}]+", "$1$2REDACTED");
    }

    private static String formatPlan(Map<String, Object> params) {
        StringBuilder sb = new StringBuilder();
        Object explanation = params.get("explanation");
        if (explanation != null) sb.append("\n[Plan] ").append(explanation).append('\n');
        Object plan = params.get("plan");
        if (plan instanceof List<?>) {
            int index = 1;
            for (Object item : (List<?>) plan) {
                if (item instanceof Map<?, ?>) {
                    Map<?, ?> step = (Map<?, ?>) item;
                    sb.append("  ").append(index++).append(". [")
                      .append(String.valueOf(step.get("status"))).append("] ")
                      .append(String.valueOf(step.get("step"))).append('\n');
                }
            }
        }
        return sb.toString();
    }

    private void notifyStarted() {
        for (CodexEventListener listener : listeners) listener.onServerStarted();
    }

    private void notifyStopped() {
        for (CodexEventListener listener : listeners) listener.onServerStopped();
    }

    private void notifyError(String message, Throwable error) {
        for (CodexEventListener listener : listeners) listener.onError(message, error);
    }

    private void notifyAppServerStderr(String line) {
        for (CodexEventListener listener : listeners) listener.onAppServerStderr(line);
    }
}








