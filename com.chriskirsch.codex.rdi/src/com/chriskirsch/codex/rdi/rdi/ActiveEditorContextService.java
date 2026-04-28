package com.chriskirsch.codex.rdi.rdi;

import java.lang.reflect.Method;

import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextSelection;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.texteditor.IDocumentProvider;
import org.eclipse.ui.texteditor.ITextEditor;

import com.ibm.etools.systems.editor.SystemTextEditor;

/** Extrae contenido y metadata del editor activo, incluyendo Remote Systems LPEX Editor. */
public class ActiveEditorContextService {
    public ActiveEditorContext capture() {
        IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
        if (window == null) return null;
        IWorkbenchPage page = window.getActivePage();
        if (page == null) return null;
        IEditorPart editor = page.getActiveEditor();
        if (editor == null) return null;

        ActiveEditorContext ctx = new ActiveEditorContext();
        ctx.editorPart = editor;
        ctx.title = editor.getTitle();
        ctx.tooltip = editor.getTitleToolTip();
        ctx.dirty = editor.isDirty();

        if (editor instanceof SystemTextEditor) {
            fillSystemTextEditor(ctx, (SystemTextEditor) editor);
        }
        if (editor instanceof ITextEditor) {
            fillTextEditor(ctx, (ITextEditor) editor);
        }
        if (ctx.content == null && editor instanceof SystemTextEditor) {
            ctx.content = ((SystemTextEditor) editor).getContent();
        }
        return ctx;
    }

    /**
     * Captura solo metadata del editor activo.
     *
     * Se usa en cada prompt para inferir la conexión IBM i activa sin leer el
     * documento completo. Así evitamos penalizar latencia cuando el usuario solo
     * quiere preguntar por objetos/bibliotecas remotas.
     */
    public ActiveEditorContext captureMetadataOnly() {
        IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
        if (window == null) return null;
        IWorkbenchPage page = window.getActivePage();
        if (page == null) return null;
        IEditorPart editor = page.getActiveEditor();
        if (editor == null) return null;

        ActiveEditorContext ctx = new ActiveEditorContext();
        ctx.editorPart = editor;
        ctx.title = editor.getTitle();
        ctx.tooltip = editor.getTitleToolTip();
        ctx.dirty = editor.isDirty();
        if (editor instanceof SystemTextEditor) {
            fillSystemTextEditor(ctx, (SystemTextEditor) editor);
        }
        return ctx;
    }

    private void fillSystemTextEditor(ActiveEditorContext ctx, SystemTextEditor editor) {
        ctx.remote = editor.isRemote();
        ctx.local = editor.isLocal();
        ctx.language = safeCall(() -> editor.getLanguage());
        Object connection = editor.getInputProperty(SystemTextEditor.PROP_CONNECTION);
        ctx.connection = safeCall(() -> describeConnection(connection, ctx.tooltip));
        ctx.sourcePath = safeCall(() -> string(editor.getInputProperty(SystemTextEditor.PROP_SRCPATH)));
        ctx.sourceType = safeCall(() -> string(editor.getInputProperty(SystemTextEditor.PROP_SRCTYPE)));
        ctx.name = safeCall(() -> string(editor.getInputProperty(SystemTextEditor.PROP_NAME)));
        ctx.encoding = safeCall(() -> detectEncoding(editor, connection));
    }

    private void fillTextEditor(ActiveEditorContext ctx, ITextEditor editor) {
        try {
            IDocumentProvider provider = editor.getDocumentProvider();
            if (provider != null) {
                IDocument document = provider.getDocument(editor.getEditorInput());
                if (document != null) ctx.content = document.get();
            }
        } catch (Exception ignored) {
            // Fallback a SystemTextEditor.getContent().
        }
        try {
            ISelection selection = editor.getSelectionProvider() == null ? null : editor.getSelectionProvider().getSelection();
            if (selection instanceof ITextSelection) {
                ITextSelection text = (ITextSelection) selection;
                ctx.selection = text.getText();
                ctx.selectionOffset = text.getOffset();
                ctx.selectionLength = text.getLength();
            }
        } catch (Exception ignored) {
            // Si una selección remota falla, no bloqueamos el flujo.
        }
    }

    private String string(Object value) { return value == null ? null : String.valueOf(value); }

    /**
     * RDi suele entregar un objeto IBMiConnection cuya representación por defecto
     * es algo como `com.ibm...IBMiConnection@504cad8`. Para la UI y el prompt eso
     * es ruido, así que intentamos extraer un nombre humano por reflexión.
     */
    private String describeConnection(Object connection, String tooltip) {
        String reflected = firstNonBlank(
                invokeString(connection, "getAliasName"),
                invokeString(connection, "getHostName"),
                invokeString(connection, "getHost"),
                invokeString(connection, "getSystemName"),
                invokeString(connection, "getConnectionName"),
                invokeString(connection, "getName"));
        if (reflected != null) return reflected;
        String parsedHost = hostFromTooltip(tooltip);
        if (parsedHost != null) return parsedHost;
        return connection == null ? null : connection.getClass().getSimpleName();
    }

    private String invokeString(Object target, String methodName) {
        if (target == null) return null;
        try {
            Method method = target.getClass().getMethod(methodName);
            Object value = method.invoke(target);
            return value == null ? null : String.valueOf(value);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * RDi puede exponer el CCSID/encoding por distintas propiedades según el
     * tipo de editor remoto. Probamos varias sin fallar el flujo si no existen.
     */
    private String detectEncoding(SystemTextEditor editor, Object connection) {
        return firstNonBlank(
                string(editor.getInputProperty("encoding")),
                string(editor.getInputProperty("ENCODING")),
                string(editor.getInputProperty("ccsid")),
                string(editor.getInputProperty("CCSID")),
                string(editor.getInputProperty("com.ibm.etools.encoding")),
                invokeString(connection, "getConnectionCCSID"),
                invokeString(connection, "getCCSID"),
                invokeString(connection, "getCcsid"));
    }

    private String hostFromTooltip(String tooltip) {
        if (tooltip == null) return null;
        int colon = tooltip.indexOf(':');
        if (colon <= 0) return null;
        String host = tooltip.substring(0, colon).trim();
        return host.isBlank() ? null : host;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private String safeCall(ThrowingSupplier supplier) {
        try { return supplier.get(); } catch (Throwable e) { return null; }
    }

    private interface ThrowingSupplier { String get() throws Exception; }
}


