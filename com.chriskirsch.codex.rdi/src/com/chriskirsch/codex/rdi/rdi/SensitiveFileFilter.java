package com.chriskirsch.codex.rdi.rdi;

import java.nio.file.Path;
import java.util.Locale;

/** Evita adjuntar archivos sensibles de forma accidental. */
public class SensitiveFileFilter {
    public boolean isSensitive(Path path) {
        return path != null && isSensitiveName(path.getFileName() == null ? null : path.getFileName().toString());
    }

    public boolean isSensitiveName(String value) {
        if (value == null || value.isBlank()) return false;
        String name = value.toLowerCase(Locale.ROOT);
        return name.equals(".env") || name.endsWith("/.env") || name.endsWith("\\.env")
                || name.endsWith(".p12") || name.endsWith(".pfx")
                || name.endsWith(".pem") || name.endsWith(".key") || name.endsWith(".jks")
                || name.endsWith(".crt") || name.endsWith(".cer")
                || name.contains("secret") || name.contains("password") || name.contains("credential")
                || name.contains("token") || name.contains("private_key")
                || name.startsWith(".");
    }
}
