package com.chriskirsch.codex.rdi.workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.jface.preference.IPreferenceStore;

import com.chriskirsch.codex.rdi.codex.Json;
import com.chriskirsch.codex.rdi.preferences.PreferenceConstants;

/** Administra workspaces locales aislados por thread Codex. */
public class CodexWorkspaceManager {
    private final IPreferenceStore preferences;

    public CodexWorkspaceManager(IPreferenceStore preferences) {
        this.preferences = preferences;
    }

    public Path root() {
        String configured = preferences.getString(PreferenceConstants.WORKSPACE_ROOT);
        if (configured != null && !configured.isBlank()) return Paths.get(configured);
        return ResourcesPlugin.getWorkspace().getRoot().getLocation().toFile().toPath().resolve(".codex-rdi");
    }

    public Path threadRoot(String threadId) throws IOException {
        Path path = root().resolve("threads").resolve(safe(threadId));
        Files.createDirectories(path.resolve("workspace"));
        Files.createDirectories(path.resolve("remote-mirrors"));
        Files.createDirectories(path.resolve("patches"));
        Files.createDirectories(path.resolve("logs"));
        Files.createDirectories(path.resolve("diagnostics"));
        return path;
    }

    public Path workspace(String threadId) throws IOException {
        return threadRoot(threadId).resolve("workspace");
    }

    public Path diagnostics(String threadId) throws IOException {
        return threadRoot(threadId == null ? "bootstrap" : threadId).resolve("diagnostics");
    }

    public RemoteMirrorMetadata writeEditorMirror(String threadId, String displayName, String content, RemoteMirrorMetadata metadata) throws IOException {
        Path dir = threadRoot(threadId).resolve("remote-mirrors");
        String fileName = safe(displayName == null || displayName.isBlank() ? "active-editor.txt" : displayName);
        Path local = dir.resolve(fileName);
        Files.writeString(local, content == null ? "" : content, StandardCharsets.UTF_8);
        metadata.threadId = threadId;
        metadata.localPath = local;
        metadata.baseHash = sha256(content == null ? "" : content);
        writeMetadata(threadId, metadata);
        return metadata;
    }

    public void writeMetadata(String threadId, RemoteMirrorMetadata metadata) throws IOException {
        Path metaFile = threadRoot(threadId).resolve("metadata.jsonl");
        List<String> lines = new ArrayList<>();
        if (Files.exists(metaFile)) lines.addAll(Files.readAllLines(metaFile, StandardCharsets.UTF_8));
        lines.add(Json.stringify(metadata.toMap()));
        Files.write(metaFile, lines, StandardCharsets.UTF_8);
    }

    public Path writePatch(String threadId, String diff) throws IOException {
        Path patch = threadRoot(threadId).resolve("patches").resolve("patch-" + System.currentTimeMillis() + ".diff");
        Files.writeString(patch, diff == null ? "" : diff, StandardCharsets.UTF_8);
        return patch;
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static String safe(String value) {
        return (value == null ? "null" : value).replaceAll("[^A-Za-z0-9._-]", "_");
    }
}


