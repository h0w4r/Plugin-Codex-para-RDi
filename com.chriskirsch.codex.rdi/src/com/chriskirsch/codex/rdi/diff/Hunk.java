package com.chriskirsch.codex.rdi.diff;

import java.util.ArrayList;
import java.util.List;

/** Hunk de unified diff. Las líneas conservan prefijo ' ', '+', '-'. */
public class Hunk {
    private int oldStart;
    private int oldCount;
    private int newStart;
    private int newCount;
    private final List<String> lines = new ArrayList<>();

    public int getOldStart() { return oldStart; }
    public void setOldStart(int oldStart) { this.oldStart = oldStart; }
    public int getOldCount() { return oldCount; }
    public void setOldCount(int oldCount) { this.oldCount = oldCount; }
    public int getNewStart() { return newStart; }
    public void setNewStart(int newStart) { this.newStart = newStart; }
    public int getNewCount() { return newCount; }
    public void setNewCount(int newCount) { this.newCount = newCount; }
    public List<String> getLines() { return lines; }
}


