package com.chriskirsch.codex.rdi.codex;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Construye comandos portables para invocar Codex desde RDi en Windows. */
public final class CodexCommandLine {
    private CodexCommandLine() {}

    public static List<String> build(String executable, String... args) {
        String exe = executable == null || executable.isBlank() ? "codex" : executable.trim();
        List<String> command = new ArrayList<>();
        String lower = exe.toLowerCase();
        if (lower.endsWith(".ps1")) {
            command.add("powershell.exe");
            command.add("-NoProfile");
            command.add("-ExecutionPolicy");
            command.add("Bypass");
            command.add("-File");
            command.add(exe);
        } else if (needsCmd(exe)) {
            command.add("cmd.exe");
            command.add("/c");
            command.add(exe);
        } else {
            command.add(exe);
        }
        command.addAll(Arrays.asList(args));
        return command;
    }

    private static boolean needsCmd(String exe) {
        // Permite resolver shims npm como codex.cmd/codex.ps1 desde PATH.
        return !(new File(exe).isAbsolute()) && !exe.toLowerCase().endsWith(".exe") && !exe.toLowerCase().endsWith(".cmd") && !exe.toLowerCase().endsWith(".bat");
    }
}


