package com.chriskirsch.codex.rdi.diagnostics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.preference.IPreferenceStore;

import com.chriskirsch.codex.rdi.Activator;
import com.chriskirsch.codex.rdi.codex.CodexCliCompatibility;
import com.chriskirsch.codex.rdi.codex.Json;
import com.chriskirsch.codex.rdi.preferences.PreferenceConstants;
import com.chriskirsch.codex.rdi.workspace.CodexWorkspaceManager;

/** Genera diagnósticos exportables sin credenciales. */
public class DiagnosticService {
    private final IPreferenceStore preferences;
    private final CodexWorkspaceManager workspaceManager;

    public DiagnosticService(IPreferenceStore preferences) {
        this.preferences = preferences;
        this.workspaceManager = new CodexWorkspaceManager(preferences);
    }

    public Path writeEnvironment(String threadId, CodexCliCompatibility.Result compatibility) throws IOException {
        Path dir = workspaceManager.diagnostics(threadId);
        Files.createDirectories(dir);
        Map<String, Object> env = new LinkedHashMap<>();
        env.put("createdAt", Instant.now().toString());
        env.put("plugin", Activator.PLUGIN_ID);
        env.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        env.put("java", System.getProperty("java.version") + " / " + System.getProperty("java.vendor"));
        env.put("eclipseProduct", Platform.getProduct() == null ? null : Platform.getProduct().getId());
        env.put("eclipseInstance", Platform.getInstanceLocation() == null ? null : String.valueOf(Platform.getInstanceLocation().getURL()));
        env.put("codexExecutable", preferences.getString(PreferenceConstants.CODEX_EXECUTABLE));
        env.put("defaultModel", preferences.getString(PreferenceConstants.DEFAULT_MODEL));
        env.put("defaultMode", preferences.getString(PreferenceConstants.DEFAULT_MODE));
        env.put("debugJsonRpc", preferences.getBoolean(PreferenceConstants.DEBUG_JSON_RPC));
        env.put("agentSandboxMode", preferences.getString(PreferenceConstants.AGENT_SANDBOX_MODE));
        env.put("agentApprovalPolicy", preferences.getString(PreferenceConstants.AGENT_APPROVAL_POLICY));
        env.put("allowNetworkAccess", preferences.getBoolean(PreferenceConstants.ALLOW_NETWORK_ACCESS));
        if (compatibility != null) {
            env.put("codexVersion", compatibility.version);
            env.put("codexCompatible", compatibility.versionCompatible);
            env.put("schemasGenerated", compatibility.schemasGenerated);
            env.put("schemaError", compatibility.schemaError);
        }
        Path file = dir.resolve("environment.json");
        Files.writeString(file, Json.stringify(env), StandardCharsets.UTF_8);
        return file;
    }

    public Path appendLog(String threadId, String line) throws IOException {
        Path dir = workspaceManager.threadRoot(threadId == null ? "bootstrap" : threadId).resolve("logs");
        Files.createDirectories(dir);
        Path file = dir.resolve("codex-rdi.log");
        Files.writeString(file, Instant.now() + " " + redact(line) + System.lineSeparator(), StandardCharsets.UTF_8,
                Files.exists(file) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
        return file;
    }

    public Path exportZip(String threadId) throws IOException {
        Path root = workspaceManager.threadRoot(threadId == null ? "bootstrap" : threadId);
        Path zip = root.resolve("diagnostics").resolve("codex-rdi-diagnostics-" + System.currentTimeMillis() + ".zip");
        Files.createDirectories(zip.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            Files.walk(root)
                .filter(Files::isRegularFile)
                .filter(path -> !path.equals(zip))
                .forEach(path -> addZipEntry(root, path, out));
        }
        return zip;
    }

    private void addZipEntry(Path root, Path path, ZipOutputStream out) {
        try {
            String name = root.relativize(path).toString().replace('\\', '/');
            out.putNextEntry(new ZipEntry(name));
            byte[] bytes = Files.readAllBytes(path);
            out.write(bytes);
            out.closeEntry();
        } catch (IOException ignored) {
            // El diagnóstico no debe romper la sesión del usuario.
        }
    }

    private String redact(String line) {
        if (!preferences.getBoolean(PreferenceConstants.REDACT_PROMPTS_IN_LOGS) || line == null) return line;
        return line.replaceAll("sk-[A-Za-z0-9_-]+", "sk-REDACTED")
                   .replaceAll("(?i)(password|token|secret)=\\S+", "$1=REDACTED");
    }
}


