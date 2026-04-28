package com.chriskirsch.codex.rdi.workspace;

import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Metadata que vincula un mirror local con su origen RDi/RSE/IBM i. */
public class RemoteMirrorMetadata {
    public String threadId;
    public String originKind;
    public String connection;
    public String host;
    public String library;
    public String sourcePhysicalFile;
    public String member;
    public String sourceType;
    public String ifsPath;
    public String remotePath;
    public String encoding;
    public String ccsid;
    public String baseHash;
    public String createdAt = Instant.now().toString();
    public Path localPath;

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("threadId", threadId);
        map.put("originKind", originKind);
        map.put("connection", connection);
        map.put("host", host);
        map.put("library", library);
        map.put("sourcePhysicalFile", sourcePhysicalFile);
        map.put("member", member);
        map.put("sourceType", sourceType);
        map.put("ifsPath", ifsPath);
        map.put("remotePath", remotePath);
        map.put("encoding", encoding);
        map.put("ccsid", ccsid);
        map.put("baseHash", baseHash);
        map.put("createdAt", createdAt);
        map.put("localPath", localPath == null ? null : localPath.toString());
        return map;
    }
}


