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
    public String type;
    public String subType;
    public String encoding;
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
                "Objeto/tipo: " + nullToEmpty(type) + " / " + nullToEmpty(subType) + "\n" +
                "Encoding: " + nullToEmpty(encoding) + "\n" +
                "Readable/Writable: " + readable + "/" + writable + "\n";
    }

    private static String nullToEmpty(String value) { return value == null ? "" : value; }
}


