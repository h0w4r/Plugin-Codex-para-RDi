package com.chriskirsch.codex.rdi.rdi;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Identifica un miembro fuente IBM i que Codex puede proponer modificar.
 *
 * El plugin nunca escribe directo al host usando este descriptor: lo usa para
 * abrir/encontrar el editor RDi/LPEX correcto y aplicar cambios al `IDocument`.
 */
public class RemoteEditTarget {
    public String connectionHint;
    public String host;
    public String library;
    public String sourceFile;
    public String member;
    public String sourceType;
    public String encoding;
    public String ccsid;
    public String baseHash;
    public String localMirrorPath;

    public String displayName() {
        return nullToEmpty(library) + "/" + nullToEmpty(sourceFile) + "(" + nullToEmpty(member) + ")";
    }

    public String identityKey() {
        return normalize(nullToEmpty(host)) + "|" + normalize(nullToEmpty(library)) + "|"
                + normalize(nullToEmpty(sourceFile)) + "|" + normalize(nullToEmpty(member));
    }

    public boolean isComplete() {
        return notBlank(library) && notBlank(sourceFile) && notBlank(member);
    }

    public RemoteEditTarget copy() {
        RemoteEditTarget copy = new RemoteEditTarget();
        copy.connectionHint = connectionHint;
        copy.host = host;
        copy.library = library;
        copy.sourceFile = sourceFile;
        copy.member = member;
        copy.sourceType = sourceType;
        copy.encoding = encoding;
        copy.ccsid = ccsid;
        copy.baseHash = baseHash;
        copy.localMirrorPath = localMirrorPath;
        return copy;
    }

    /**
     * Determina si un path de unified diff parece apuntar a este miembro.
     *
     * Codex puede emitir rutas como:
     * - TESTING.PF
     * - CEHP1/QDDSSRC(TESTING.PF)
     * - /QSYS.LIB/CEHP1.LIB/QDDSSRC.FILE/TESTING.PF.MBR
     * - remote-mirrors/TESTING.PF
     */
    public boolean matchesDiffPath(String path) {
        if (!isComplete() || path == null || path.isBlank()) return false;
        String candidate = normalize(path);
        String lib = normalize(library);
        String spf = normalize(sourceFile);
        String mbr = normalize(member);
        String qsysPath = normalize("/QSYS.LIB/" + library + ".LIB/" + sourceFile + ".FILE/" + member + ".MBR");
        String traditional = normalize(library + "/" + sourceFile + "(" + member + ")");
        boolean mentionsLibrary = candidate.contains(lib);
        boolean mentionsSourceFile = candidate.contains(spf);
        boolean mentionsMember = candidate.contains(mbr);
        boolean appearsQualifiedWithAnotherLibrary = mentionsSourceFile
                && candidate.contains("/")
                && !mentionsLibrary
                && candidate.indexOf(spf) > 0;
        return candidate.contains(qsysPath)
                || candidate.contains(traditional)
                || (mentionsMember && mentionsLibrary && mentionsSourceFile)
                || (mentionsMember && mentionsSourceFile && !appearsQualifiedWithAnotherLibrary)
                || (candidate.endsWith("/" + mbr) && !appearsQualifiedWithAnotherLibrary)
                || candidate.equals(mbr);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("connectionHint", connectionHint);
        map.put("host", host);
        map.put("library", library);
        map.put("sourceFile", sourceFile);
        map.put("member", member);
        map.put("sourceType", sourceType);
        map.put("encoding", encoding);
        map.put("ccsid", ccsid);
        map.put("baseHash", baseHash);
        map.put("localMirrorPath", localMirrorPath);
        return map;
    }

    private boolean notBlank(String value) { return value != null && !value.isBlank(); }
    private String nullToEmpty(String value) { return value == null ? "" : value; }

    private String normalize(String value) {
        if (value == null) return "";
        String normalized = value.toUpperCase(Locale.ROOT)
                .replace('\\', '/')
                .replace(".LIB", "")
                .replace(".FILE", "")
                .replace(".MBR", "")
                .replace(" ", "")
                .trim();
        if (normalized.startsWith("A/") || normalized.startsWith("B/")) normalized = normalized.substring(2);
        return normalized;
    }
}
