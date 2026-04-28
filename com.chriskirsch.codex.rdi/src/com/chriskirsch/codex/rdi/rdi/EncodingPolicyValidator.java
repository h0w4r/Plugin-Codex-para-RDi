package com.chriskirsch.codex.rdi.rdi;

import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Valida riesgos básicos de encoding/CCSID y columnas sensibles IBM i. */
public class EncodingPolicyValidator {
    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d{2,5})");

    public ValidationResult validate(String content, String encoding, int maxLineLength) {
        return validate(content, encoding, maxLineLength, null);
    }

    /**
     * Valida que el patch resultante no rompa restricciones típicas de fuentes
     * IBM i: CCSID destino, longitud de registro y columnas fixed-format.
     */
    public ValidationResult validate(String content, String encodingOrCcsid, int maxLineLength, String sourceType) {
        if (content == null) return ValidationResult.ok();

        String normalizedSourceType = sourceType == null ? "" : sourceType.toUpperCase(Locale.ROOT);
        boolean fixedSensitive = isFixedSensitive(normalizedSourceType);
        String[] lines = content.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);

        if (fixedSensitive) {
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].indexOf('\t') >= 0) {
                    return ValidationResult.fail("La línea " + (i + 1)
                            + " contiene tabuladores. En fuentes IBM i fixed-format ("
                            + normalizedSourceType + ") eso puede desplazar columnas significativas.");
                }
            }
        }

        int effectiveMax = maxLineLength;
        if (fixedSensitive && effectiveMax <= 0) effectiveMax = 112;
        if (effectiveMax > 0) {
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].length() > effectiveMax) {
                    return ValidationResult.fail("La línea " + (i + 1) + " excede " + effectiveMax
                            + " columnas. Riesgo de truncamiento o ruptura de fuente legacy/fixed-format.");
                }
            }
        }

        Charset charset = charsetFromEncoding(encodingOrCcsid);
        if (encodingOrCcsid != null && !encodingOrCcsid.isBlank()) {
            if (charset == null) {
                return ValidationResult.fail("No se reconoce el encoding/CCSID destino: " + encodingOrCcsid
                        + ". Se bloquea el patch para evitar conversión destructiva.");
            }
            try {
                CharsetEncoder encoder = charset.newEncoder();
                if (!encoder.canEncode(content)) {
                    return ValidationResult.fail("El contenido contiene caracteres no representables en encoding/CCSID destino: "
                            + encodingOrCcsid + " (Java charset " + charset.name() + ").");
                }
            } catch (Exception e) {
                return ValidationResult.fail("No se pudo validar encoding/CCSID " + encodingOrCcsid + ": " + e.getMessage());
            }
        }

        return ValidationResult.ok();
    }

    /** Resuelve CCSID numéricos de IBM i a nombres de charset Java conocidos. */
    public static Charset charsetFromEncoding(String encodingOrCcsid) {
        String charsetName = charsetNameFromEncoding(encodingOrCcsid);
        if (charsetName == null || charsetName.isBlank()) return null;
        try {
            return Charset.forName(charsetName);
        } catch (Exception e) {
            return null;
        }
    }

    public static String charsetNameFromEncoding(String encodingOrCcsid) {
        if (encodingOrCcsid == null || encodingOrCcsid.isBlank()) return null;
        String value = encodingOrCcsid.trim();
        String upper = value.toUpperCase(Locale.ROOT);
        if (upper.contains("UTF-8") || "1208".equals(onlyNumber(value))) return "UTF-8";
        if (upper.contains("UTF-16")) return "UTF-16";

        String number = onlyNumber(value);
        if (number != null) {
            switch (number) {
                case "37": return "Cp037";
                case "273": return "Cp273";
                case "280": return "Cp280";
                case "284": return "Cp284";
                case "285": return "Cp285";
                case "297": return "Cp297";
                case "500": return "Cp500";
                case "870": return "Cp870";
                case "875": return "Cp875";
                case "1026": return "Cp1026";
                case "1140": return "Cp1140";
                case "1141": return "Cp1141";
                case "1142": return "Cp1142";
                case "1143": return "Cp1143";
                case "1144": return "Cp1144";
                case "1145": return "Cp1145";
                case "1146": return "Cp1146";
                case "1147": return "Cp1147";
                case "1148": return "Cp1148";
                case "1149": return "Cp1149";
                default:
                    // Último intento: IBM i y Java suelen aceptar IBMxxxx/Cpxxxx.
                    return number.length() <= 3 ? "Cp" + String.format(Locale.ROOT, "%03d", Integer.parseInt(number)) : "Cp" + number;
            }
        }
        return value;
    }

    private boolean isFixedSensitive(String sourceType) {
        if (sourceType == null) return false;
        return sourceType.contains("RPG")
                || sourceType.contains("RPGLE")
                || sourceType.contains("CBL")
                || sourceType.contains("COBOL")
                || sourceType.contains("DDS")
                || sourceType.equals("PF")
                || sourceType.equals("LF");
    }

    private static String onlyNumber(String value) {
        if (value == null) return null;
        Matcher matcher = NUMBER_PATTERN.matcher(value);
        return matcher.find() ? matcher.group(1) : null;
    }

    public static class ValidationResult {
        public final boolean allowed;
        public final boolean warning;
        public final String message;

        private ValidationResult(boolean allowed, boolean warning, String message) {
            this.allowed = allowed;
            this.warning = warning;
            this.message = message;
        }

        public static ValidationResult ok() { return new ValidationResult(true, false, "OK"); }
        public static ValidationResult warn(String message) { return new ValidationResult(true, true, message); }
        public static ValidationResult fail(String message) { return new ValidationResult(false, false, message); }
    }
}
