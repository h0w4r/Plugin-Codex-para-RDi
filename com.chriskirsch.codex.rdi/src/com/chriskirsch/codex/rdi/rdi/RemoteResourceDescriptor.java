package com.chriskirsch.codex.rdi.rdi;

/** Descriptor de un recurso remoto seleccionado en RSE Navigator. */
public class RemoteResourceDescriptor {
    public String kind;
    public String name;
    public String absolutePath;
    public String parentPath;
    public String host;
    public String connection;
    public String library;
    public String sourceFile;
    public String member;
    public String type;
    public String subType;
    public String encoding;
    public String ccsid;
    public boolean readable;
    public boolean writable;

    public String toPromptContext() {
        return "Recurso remoto RSE/IBM i\n" +
                "Tipo: " + kind + "\n" +
                "Nombre: " + nullToEmpty(name) + "\n" +
                "Ruta absoluta: " + nullToEmpty(absolutePath) + "\n" +
                "Host: " + nullToEmpty(host) + "\n" +
                "Conexión: " + nullToEmpty(connection) + "\n" +
                "Biblioteca: " + nullToEmpty(library) + "\n" +
                "Source file: " + nullToEmpty(sourceFile) + "\n" +
                "Miembro: " + nullToEmpty(member) + "\n" +
                "Objeto/tipo: " + nullToEmpty(type) + " / " + nullToEmpty(subType) + "\n" +
                "Encoding/CCSID: " + nullToEmpty(encoding) + " / " + nullToEmpty(ccsid) + "\n" +
                "Readable/Writable: " + readable + "/" + writable + "\n";
    }

    private static String nullToEmpty(String value) { return value == null ? "" : value; }
}


