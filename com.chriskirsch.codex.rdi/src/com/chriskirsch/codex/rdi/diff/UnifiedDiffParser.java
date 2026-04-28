package com.chriskirsch.codex.rdi.diff;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parser simple de unified diff suficiente para patches generados por Codex. */
public class UnifiedDiffParser {
    private static final Pattern HUNK_HEADER = Pattern.compile("@@ -(\\d+)(?:,(\\d+))? \\+(\\d+)(?:,(\\d+))? @@.*");

    public List<FilePatch> parse(String diff) {
        List<FilePatch> patches = new ArrayList<>();
        if (diff == null || diff.isBlank()) return patches;
        String[] lines = diff.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        FilePatch current = null;
        Hunk currentHunk = null;
        for (String line : lines) {
            if (line.startsWith("diff --git ")) {
                current = new FilePatch();
                patches.add(current);
                currentHunk = null;
            } else if (line.startsWith("--- ")) {
                if (current == null) { current = new FilePatch(); patches.add(current); }
                current.setOldPath(cleanPath(line.substring(4)));
            } else if (line.startsWith("+++ ")) {
                if (current == null) { current = new FilePatch(); patches.add(current); }
                current.setNewPath(cleanPath(line.substring(4)));
            } else if (line.startsWith("@@ ")) {
                if (current == null) { current = new FilePatch(); patches.add(current); }
                currentHunk = parseHunkHeader(line);
                current.getHunks().add(currentHunk);
            } else if (currentHunk != null && (line.startsWith(" ") || line.startsWith("+") || line.startsWith("-") || line.startsWith("\\ No newline"))) {
                if (!line.startsWith("\\ No newline")) currentHunk.getLines().add(line);
            }
        }
        return patches;
    }

    private Hunk parseHunkHeader(String line) {
        Matcher matcher = HUNK_HEADER.matcher(line);
        if (!matcher.matches()) throw new IllegalArgumentException("Cabecera hunk inválida: " + line);
        Hunk hunk = new Hunk();
        hunk.setOldStart(Integer.parseInt(matcher.group(1)));
        hunk.setOldCount(matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2)));
        hunk.setNewStart(Integer.parseInt(matcher.group(3)));
        hunk.setNewCount(matcher.group(4) == null ? 1 : Integer.parseInt(matcher.group(4)));
        return hunk;
    }

    private String cleanPath(String path) {
        String value = path.trim();
        if (value.startsWith("a/") || value.startsWith("b/")) value = value.substring(2);
        if ("/dev/null".equals(value)) return value;
        return value;
    }
}


