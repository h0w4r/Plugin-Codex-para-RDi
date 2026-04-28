package com.chriskirsch.codex.rdi.diff;

import java.util.ArrayList;
import java.util.List;

/** Aplica unified diff a un contenido de texto preservando el fin de línea dominante. */
public class DocumentPatchApplier {
    public PatchApplyResult apply(String original, String diff) {
        List<FilePatch> patches;
        try {
            patches = new UnifiedDiffParser().parse(diff);
        } catch (Exception e) {
            return PatchApplyResult.failure("No se pudo parsear el diff: " + e.getMessage());
        }
        if (patches.isEmpty()) return PatchApplyResult.failure("El diff no contiene cambios aplicables");
        FilePatch patch = patches.get(0);
        if (patches.size() > 1) {
            // MVP: el editor activo representa un archivo. Otros archivos quedan para iteración posterior.
        }
        return applyPatch(original == null ? "" : original, patch);
    }

    private PatchApplyResult applyPatch(String original, FilePatch patch) {
        String eol = detectEol(original);
        boolean hadTrailingEol = original.endsWith("\n") || original.endsWith("\r");
        List<String> lines = splitLines(original);
        int offsetDelta = 0;
        for (Hunk hunk : patch.getHunks()) {
            int index = Math.max(0, hunk.getOldStart() - 1 + offsetDelta);
            for (String raw : hunk.getLines()) {
                if (raw.isEmpty()) continue;
                char op = raw.charAt(0);
                String text = raw.length() > 1 ? raw.substring(1) : "";
                if (op == ' ') {
                    if (!matches(lines, index, text)) {
                        return PatchApplyResult.failure("Conflicto de contexto en línea " + (index + 1) + ". El editor cambió desde que Codex generó el patch.");
                    }
                    index++;
                } else if (op == '-') {
                    if (!matches(lines, index, text)) {
                        return PatchApplyResult.failure("Conflicto eliminando línea " + (index + 1) + ". Se esperaba: " + text);
                    }
                    lines.remove(index);
                    offsetDelta--;
                } else if (op == '+') {
                    lines.add(index, text);
                    index++;
                    offsetDelta++;
                }
            }
        }
        String joined = String.join(eol, lines);
        if (hadTrailingEol && !joined.endsWith(eol)) joined += eol;
        return PatchApplyResult.success(joined);
    }

    private boolean matches(List<String> lines, int index, String expected) {
        return index >= 0 && index < lines.size() && lines.get(index).equals(expected);
    }

    private List<String> splitLines(String value) {
        String normalized = value.replace("\r\n", "\n").replace('\r', '\n');
        String[] split = normalized.split("\n", -1);
        int length = split.length;
        if (length > 0 && split[length - 1].isEmpty()) length--;
        List<String> lines = new ArrayList<>(length);
        for (int i = 0; i < length; i++) lines.add(split[i]);
        return lines;
    }

    private String detectEol(String text) {
        int crlf = text.indexOf("\r\n");
        if (crlf >= 0) return "\r\n";
        if (text.indexOf('\r') >= 0) return "\r";
        return "\n";
    }
}


