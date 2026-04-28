package com.chriskirsch.codex.rdi.codex;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/** Localiza el ejecutable real de Codex, prefiriendo .cmd sobre .ps1 en Windows. */
public final class CodexCliLocator {
    private CodexCliLocator() {}

    public static String resolve(String configured) {
        if (configured != null && !configured.isBlank() && !"codex".equalsIgnoreCase(configured.trim())) {
            return configured.trim();
        }
        List<String> candidates = whereCodex();
        for (String candidate : candidates) {
            String lower = candidate.toLowerCase();
            if (lower.endsWith("codex.cmd") || lower.endsWith("codex.exe")) {
                return candidate;
            }
        }
        if (!candidates.isEmpty()) return candidates.get(0);
        return "codex";
    }

    private static List<String> whereCodex() {
        List<String> values = new ArrayList<>();
        try {
            Process process = new ProcessBuilder("cmd.exe", "/c", "where", "codex")
                    .redirectErrorStream(true)
                    .start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), Charset.defaultCharset()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) values.add(line.trim());
                }
            }
            process.waitFor();
        } catch (Exception ignored) {
            // Si where falla, CodexCommandLine intentará resolver "codex" con cmd.exe.
        }
        return values;
    }
}


