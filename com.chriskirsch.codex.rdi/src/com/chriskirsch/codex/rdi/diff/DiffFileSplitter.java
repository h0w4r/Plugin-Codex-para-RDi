package com.chriskirsch.codex.rdi.diff;

import java.util.ArrayList;
import java.util.List;

/**
 * Divide unified diffs multiarchivo sin depender de filesystem local.
 *
 * El parser formal {@link UnifiedDiffParser} sirve para aplicar hunks; esta clase
 * conserva el texto exacto de cada archivo para poder pasarlo intacto al aplicador
 * cuando se selecciona/rutea un miembro IBM i específico.
 */
public class DiffFileSplitter {
    public List<DiffFileSlice> split(String diff) {
        List<DiffFileSlice> slices = new ArrayList<>();
        if (diff == null || diff.isBlank()) return slices;

        String normalized = stripReviewHeader(diff).replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        StringBuilder current = new StringBuilder();
        String oldPath = null;
        String newPath = null;
        int hunkCount = 0;
        boolean sawHunk = false;

        for (String line : lines) {
            boolean startsNewGitFile = line.startsWith("diff --git ");
            boolean startsNewPlainFile = line.startsWith("--- ") && sawHunk;
            if ((startsNewGitFile || startsNewPlainFile) && current.length() > 0) {
                addSlice(slices, oldPath, newPath, current.toString(), hunkCount);
                current.setLength(0);
                oldPath = null;
                newPath = null;
                hunkCount = 0;
                sawHunk = false;
            }

            current.append(line).append('\n');
            if (line.startsWith("--- ")) oldPath = cleanPath(line.substring(4));
            if (line.startsWith("+++ ")) newPath = cleanPath(line.substring(4));
            if (line.startsWith("@@ ")) {
                hunkCount++;
                sawHunk = true;
            }
        }
        addSlice(slices, oldPath, newPath, current.toString(), hunkCount);
        return slices;
    }

    /**
     * Diff Review agrega comentarios con '#'. El aplicador no los entiende, por
     * eso esta rutina permite que botones copien/apliquen texto desde el panel.
     */
    public String stripReviewHeader(String diff) {
        if (diff == null) return "";
        String normalized = diff.replace("\r\n", "\n").replace('\r', '\n');
        int git = normalized.indexOf("diff --git ");
        int plain = normalized.indexOf("--- ");
        int start;
        if (git >= 0 && plain >= 0) start = Math.min(git, plain);
        else start = Math.max(git, plain);
        return start > 0 ? normalized.substring(start) : normalized;
    }

    private void addSlice(List<DiffFileSlice> slices, String oldPath, String newPath, String text, int hunkCount) {
        if (text == null || text.isBlank() || hunkCount <= 0) return;
        slices.add(new DiffFileSlice(oldPath, newPath, text, hunkCount));
    }

    private String cleanPath(String path) {
        if (path == null) return null;
        String value = path.trim();
        int tab = value.indexOf('\t');
        if (tab >= 0) value = value.substring(0, tab).trim();
        if (value.startsWith("a/") || value.startsWith("b/")) value = value.substring(2);
        return value;
    }
}
