package com.chriskirsch.codex.rdi.rdi;

/** Snapshot textual y metadata del editor activo en RDi/Eclipse. */
public class ActiveEditorContext {
    public String title;
    public String tooltip;
    public String content;
    public String selection;
    public int selectionOffset;
    public int selectionLength;
    public boolean remote;
    public boolean local;
    public boolean dirty;
    public String language;
    public String connection;
    public String sourcePath;
    public String sourceType;
    public String name;
    public String encoding;
    public Object editorPart;

    public boolean hasSelection() {
        return selection != null && !selection.isEmpty();
    }

    public String toPromptContext() {
        StringBuilder sb = new StringBuilder();
        sb.append("Contexto del editor activo RDi/LPEX\n");
        sb.append("Título: ").append(nullToEmpty(title)).append('\n');
        sb.append("Tooltip: ").append(nullToEmpty(tooltip)).append('\n');
        sb.append("Remoto: ").append(remote).append(" | Local: ").append(local).append(" | Dirty: ").append(dirty).append('\n');
        sb.append("Lenguaje: ").append(nullToEmpty(language)).append('\n');
        sb.append("Conexión: ").append(nullToEmpty(connection)).append('\n');
        sb.append("Source path: ").append(nullToEmpty(sourcePath)).append('\n');
        sb.append("Source type: ").append(nullToEmpty(sourceType)).append('\n');
        sb.append("Encoding/CCSID: ").append(nullToEmpty(encoding)).append('\n');
        if (hasSelection()) {
            sb.append("\n<seleccion offset=\"").append(selectionOffset).append("\" length=\"").append(selectionLength).append("\">\n");
            sb.append(selection).append("\n</seleccion>\n");
        }
        sb.append("\n<contenido_editor>\n").append(nullToEmpty(content)).append("\n</contenido_editor>\n");
        return sb.toString();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}


