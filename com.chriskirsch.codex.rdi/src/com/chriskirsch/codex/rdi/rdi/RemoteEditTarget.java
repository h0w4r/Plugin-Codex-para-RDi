package com.chriskirsch.codex.rdi.rdi;

import java.util.LinkedHashMap;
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

    public boolean isComplete() {
        return notBlank(library) && notBlank(sourceFile) && notBlank(member);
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
}
