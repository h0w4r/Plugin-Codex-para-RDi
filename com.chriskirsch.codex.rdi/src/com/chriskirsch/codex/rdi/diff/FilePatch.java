package com.chriskirsch.codex.rdi.diff;

import java.util.ArrayList;
import java.util.List;

/** Representa los cambios de un archivo dentro de un unified diff. */
public class FilePatch {
    private String oldPath;
    private String newPath;
    private final List<Hunk> hunks = new ArrayList<>();

    public String getOldPath() { return oldPath; }
    public void setOldPath(String oldPath) { this.oldPath = oldPath; }
    public String getNewPath() { return newPath; }
    public void setNewPath(String newPath) { this.newPath = newPath; }
    public List<Hunk> getHunks() { return hunks; }
}


