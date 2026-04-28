package com.chriskirsch.codex.rdi.workspace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Política ligera de exclusiones para no adjuntar/mirrorizar archivos sensibles.
 *
 * Soporta un subconjunto útil de `.gitignore`, `.codexignore` y
 * `.rdi-codexignore`: comentarios, líneas vacías, coincidencia por nombre,
 * prefijo de ruta, comodines simples `*` y negaciones básicas `!patrón`.
 */
public class WorkspaceIgnorePolicy {
    private static final String[] IGNORE_FILES = { ".gitignore", ".codexignore", ".rdi-codexignore" };

    private final List<Rule> rules = new ArrayList<>();

    public static WorkspaceIgnorePolicy load(Path workspaceRoot) {
        WorkspaceIgnorePolicy policy = new WorkspaceIgnorePolicy();
        if (workspaceRoot == null) return policy;
        for (String ignoreFile : IGNORE_FILES) {
            policy.loadFile(workspaceRoot.resolve(ignoreFile));
        }
        return policy;
    }

    public boolean isIgnored(Path root, Path candidate) {
        if (candidate == null) return false;
        String normalized = normalize(root, candidate);
        boolean ignored = false;
        for (Rule rule : rules) {
            if (rule.matches(normalized)) ignored = !rule.negated;
        }
        return ignored;
    }

    private void loadFile(Path file) {
        if (file == null || !Files.isRegularFile(file)) return;
        try {
            for (String raw : Files.readAllLines(file)) {
                String line = raw == null ? "" : raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                rules.add(new Rule(line));
            }
        } catch (IOException ignored) {
            // Las exclusiones son defensa adicional; no deben bloquear la UI.
        }
    }

    private static String normalize(Path root, Path candidate) {
        Path relative = candidate;
        try {
            if (root != null && candidate.toAbsolutePath().startsWith(root.toAbsolutePath())) {
                relative = root.toAbsolutePath().relativize(candidate.toAbsolutePath());
            }
        } catch (Exception ignored) {}
        return relative.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
    }

    private static final class Rule {
        private final boolean negated;
        private final String pattern;

        Rule(String raw) {
            String value = raw.trim();
            this.negated = value.startsWith("!");
            if (negated) value = value.substring(1).trim();
            if (value.startsWith("/")) value = value.substring(1);
            this.pattern = value.replace('\\', '/').toLowerCase(Locale.ROOT);
        }

        boolean matches(String path) {
            if (pattern.isEmpty()) return false;
            if (pattern.endsWith("/")) return path.startsWith(pattern.substring(0, pattern.length() - 1));
            if (pattern.indexOf('*') >= 0) {
                String regex = pattern.replace(".", "\\.").replace("*", ".*");
                return path.matches(regex) || fileName(path).matches(regex);
            }
            return path.equals(pattern) || path.endsWith("/" + pattern) || fileName(path).equals(pattern) || path.startsWith(pattern + "/");
        }

        private String fileName(String path) {
            int slash = path.lastIndexOf('/');
            return slash >= 0 ? path.substring(slash + 1) : path;
        }
    }
}
