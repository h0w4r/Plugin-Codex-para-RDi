package com.chriskirsch.codex.rdi.codex;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Valida versión, capacidades y schemas de `codex app-server`. */
public final class CodexCliCompatibility {
    public static final String MINIMUM_VERSION = "0.125.0";

    private final String executable;

    public CodexCliCompatibility(String executable) {
        this.executable = CodexCliLocator.resolve(executable);
    }

    public Result check(Path diagnosticsDir) {
        Result result = new Result();
        result.executable = executable;
        result.checkedAt = Instant.now().toString();
        try {
            result.versionOutput = run(executable, "--version");
            result.version = extractVersion(result.versionOutput);
            result.minimumVersion = MINIMUM_VERSION;
            result.versionCompatible = compareVersions(result.version, MINIMUM_VERSION) >= 0;
            result.appServerHelp = run(executable, "app-server", "--help");
            result.supportsSchemaGeneration = result.appServerHelp.contains("generate-json-schema") && result.appServerHelp.contains("generate-ts");
            if (diagnosticsDir != null) {
                Files.createDirectories(diagnosticsDir);
                writeFile(diagnosticsDir.resolve("codex-version.txt"), result.versionOutput);
                writeFile(diagnosticsDir.resolve("codex-app-server-help.txt"), result.appServerHelp);
                if (result.supportsSchemaGeneration) {
                    generateSchemas(diagnosticsDir.resolve("schemas"), result);
                }
            }
            result.protocolCompatible = validateRequiredProtocol(diagnosticsDir == null ? null : diagnosticsDir.resolve("schemas"), result);
        } catch (Exception e) {
            result.error = e.getMessage();
            result.versionCompatible = false;
            result.protocolCompatible = false;
        }
        return result;
    }

    private void generateSchemas(Path schemaDir, Result result) {
        try {
            Files.createDirectories(schemaDir);
            result.jsonSchemaOutput = run(executable, "app-server", "generate-json-schema", "--out", schemaDir.toString());
            result.tsSchemaOutput = run(executable, "app-server", "generate-ts", "--out", schemaDir.toString());
            result.schemasGenerated = true;
        } catch (Exception e) {
            result.schemasGenerated = false;
            result.schemaError = e.getMessage();
        }
    }

    /**
     * Validación pragmática del contrato del app-server generado por la misma
     * versión local del CLI. No reemplaza un validador JSON Schema completo,
     * pero detecta temprano el caso más peligroso para este plugin: que el CLI
     * deje de exponer métodos/notificaciones críticos.
     */
    private static boolean validateRequiredProtocol(Path schemaDir, Result result) {
        result.protocolWarnings = new ArrayList<>();
        if (!result.supportsSchemaGeneration) {
            result.protocolWarnings.add("El CLI no expone generación de schemas; se validará solo por versión mínima.");
            return result.versionCompatible;
        }
        if (!result.schemasGenerated || schemaDir == null) {
            result.protocolWarnings.add("No se pudieron generar schemas; revisar salida de diagnóstico.");
            return false;
        }
        try {
            String client = Files.readString(schemaDir.resolve("ClientRequest.json"));
            String server = Files.readString(schemaDir.resolve("ServerNotification.json"));
            requireContains(client, result.protocolWarnings, "initialize");
            requireContains(client, result.protocolWarnings, "thread/start");
            requireContains(client, result.protocolWarnings, "turn/start");
            requireContains(client, result.protocolWarnings, "skills/list");
            requireContains(server, result.protocolWarnings, "item/agentMessage/delta");
            requireContains(server, result.protocolWarnings, "item/plan/delta");
            requireContains(server, result.protocolWarnings, "turn/diff/updated");
            requireContains(server, result.protocolWarnings, "turn/plan/updated");
            return result.protocolWarnings.isEmpty();
        } catch (Exception e) {
            result.protocolWarnings.add("No se pudieron leer schemas generados: " + e.getMessage());
            return false;
        }
    }

    private static void requireContains(String schema, List<String> warnings, String token) {
        if (schema == null || !schema.contains("\"" + token + "\"")) {
            warnings.add("Método/notificación no encontrado en schema: " + token);
        }
    }

    private static void writeFile(Path path, String text) throws Exception {
        Files.writeString(path, text == null ? "" : text);
    }

    private static String run(String executable, String... args) throws Exception {
        List<String> command = CodexCommandLine.build(executable, args);
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.defaultCharset()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append(System.lineSeparator());
            }
        }
        int exit = p.waitFor();
        if (exit != 0) {
            throw new IllegalStateException("Comando falló (" + exit + "): " + String.join(" ", command) + System.lineSeparator() + output);
        }
        return output.toString();
    }

    private static String extractVersion(String output) {
        if (output == null) return "0.0.0";
        for (String token : output.split("\\s+")) {
            if (token.matches("\\d+\\.\\d+\\.\\d+.*")) return token.replaceAll("[^0-9.].*$", "");
        }
        return "0.0.0";
    }

    static int compareVersions(String left, String right) {
        int[] a = parseVersion(left);
        int[] b = parseVersion(right);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int av = i < a.length ? a[i] : 0;
            int bv = i < b.length ? b[i] : 0;
            if (av != bv) return Integer.compare(av, bv);
        }
        return 0;
    }

    private static int[] parseVersion(String value) {
        String[] parts = value == null ? new String[0] : value.split("\\.");
        int[] out = new int[Math.max(3, parts.length)];
        for (int i = 0; i < parts.length; i++) {
            try { out[i] = Integer.parseInt(parts[i].replaceAll("\\D.*$", "")); }
            catch (Exception ignored) { out[i] = 0; }
        }
        return out;
    }

    public static final class Result {
        public String executable;
        public String checkedAt;
        public String version;
        public String minimumVersion;
        public String versionOutput;
        public String appServerHelp;
        public String jsonSchemaOutput;
        public String tsSchemaOutput;
        public String error;
        public String schemaError;
        public List<String> protocolWarnings = new ArrayList<>();
        public boolean versionCompatible;
        public boolean protocolCompatible;
        public boolean supportsSchemaGeneration;
        public boolean schemasGenerated;

        public String toDisplayString() {
            StringBuilder sb = new StringBuilder();
            sb.append("Codex executable: ").append(executable).append('\n');
            sb.append("Versión detectada: ").append(version).append('\n');
            sb.append("Versión mínima: ").append(minimumVersion).append('\n');
            sb.append("Compatible: ").append(versionCompatible).append('\n');
            sb.append("Protocolo compatible: ").append(protocolCompatible).append('\n');
            sb.append("Schemas soportados: ").append(supportsSchemaGeneration).append('\n');
            sb.append("Schemas generados: ").append(schemasGenerated).append('\n');
            if (protocolWarnings != null && !protocolWarnings.isEmpty()) {
                sb.append("Advertencias protocolo:\n");
                for (String warning : protocolWarnings) sb.append(" - ").append(warning).append('\n');
            }
            if (schemaError != null) sb.append("Error schemas: ").append(schemaError).append('\n');
            if (error != null) sb.append("Error: ").append(error).append('\n');
            return sb.toString();
        }
    }
}


