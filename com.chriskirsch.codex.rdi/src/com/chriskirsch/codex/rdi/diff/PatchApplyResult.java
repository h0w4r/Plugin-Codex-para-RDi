package com.chriskirsch.codex.rdi.diff;

/** Resultado de aplicar un patch sobre texto/documento. */
public class PatchApplyResult {
    private final boolean success;
    private final String content;
    private final String message;

    private PatchApplyResult(boolean success, String content, String message) {
        this.success = success;
        this.content = content;
        this.message = message;
    }

    public static PatchApplyResult success(String content) {
        return new PatchApplyResult(true, content, "Patch aplicado correctamente");
    }

    public static PatchApplyResult success(String content, String message) {
        return new PatchApplyResult(true, content, message == null || message.isBlank() ? "Patch aplicado correctamente" : message);
    }

    public static PatchApplyResult failure(String message) {
        return new PatchApplyResult(false, null, message);
    }

    public boolean isSuccess() { return success; }
    public String getContent() { return content; }
    public String getMessage() { return message; }
}
