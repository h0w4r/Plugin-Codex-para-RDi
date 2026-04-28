package com.chriskirsch.codex.rdi.diff;

/**
 * Fragmento de unified diff correspondiente a un solo archivo.
 *
 * Se usa para enrutar cambios multiarchivo hacia el editor remoto IBM i correcto
 * antes de tocar el {@code IDocument}; el app-server puede devolver varios
 * archivos en un mismo patch y RDi necesita aplicar cada parte al miembro
 * adecuado.
 */
public class DiffFileSlice {
    private final String oldPath;
    private final String newPath;
    private final String diffText;
    private final int hunkCount;

    public DiffFileSlice(String oldPath, String newPath, String diffText, int hunkCount) {
        this.oldPath = oldPath;
        this.newPath = newPath;
        this.diffText = diffText == null ? "" : diffText;
        this.hunkCount = hunkCount;
    }

    public String getOldPath() { return oldPath; }
    public String getNewPath() { return newPath; }
    public String getDiffText() { return diffText; }
    public int getHunkCount() { return hunkCount; }

    public String displayPath() {
        if (newPath != null && !newPath.isBlank() && !"/dev/null".equals(newPath)) return newPath;
        if (oldPath != null && !oldPath.isBlank()) return oldPath;
        return "<archivo>";
    }
}
