package com.chriskirsch.codex.rdi.rdi;

import java.util.Locale;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.jface.text.IDocument;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IEditorReference;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.texteditor.IDocumentProvider;
import org.eclipse.ui.texteditor.ITextEditor;

import com.chriskirsch.codex.rdi.diff.DocumentPatchApplier;
import com.chriskirsch.codex.rdi.diff.PatchApplyResult;
import com.chriskirsch.codex.rdi.preferences.PreferenceConstants;
import com.chriskirsch.codex.rdi.workspace.CodexWorkspaceManager;
import com.ibm.etools.iseries.subsystems.qsys.api.IBMiConnection;
import com.ibm.etools.systems.editor.SystemTextEditor;

/**
 * Aplica patches al editor RDi/LPEX, nunca directo al host IBM i.
 *
 * El servicio puede operar sobre el editor activo o sobre un target remoto IBM i
 * explícito. En ambos casos el cambio se aplica al IDocument del editor, dejando
 * el buffer dirty salvo que el usuario confirme guardar.
 */
public class RdiEditorPatchService {
    private static final long EDITOR_OPEN_TIMEOUT_MS = 8000L;

    private final IPreferenceStore preferences;
    private String lastBeforeContent;
    private String lastBeforeHash;
    private IEditorPart lastPatchedEditor;

    public RdiEditorPatchService(IPreferenceStore preferences) {
        this.preferences = preferences;
    }

    public PatchApplyResult applyToActiveEditor(String diff, boolean saveAfterApply) {
        return applyToActiveEditor(diff, saveAfterApply, null);
    }

    /**
     * Aplica un unified diff validando, cuando se conoce, que el buffer actual
     * coincide con el hash base usado por Codex para generar el patch.
     */
    public PatchApplyResult applyToActiveEditor(String diff, boolean saveAfterApply, String expectedBaseHash) {
        try {
            IEditorPart part = activeEditor();
            if (part == null) return PatchApplyResult.failure("No hay editor activo para aplicar el patch.");
            return applyToEditorPart(part, diff, saveAfterApply, expectedBaseHash, null, null, "editor activo");
        } catch (Exception e) {
            return PatchApplyResult.failure("Error aplicando patch al IDocument: " + e.getMessage());
        }
    }

    /**
     * Aplica un diff sobre el editor remoto IBM i que corresponde al target.
     *
     * Si el miembro aún no está abierto, se abre usando la conexión RDi/RSE ya
     * existente. Después se vuelve a buscar el editor y se modifica su IDocument.
     */
    public PatchApplyResult applyToRemoteTarget(String diff, boolean saveAfterApply, String expectedBaseHash, RemoteEditTarget target) {
        try {
            if (target == null || !target.isComplete()) {
                return applyToActiveEditor(diff, saveAfterApply, expectedBaseHash);
            }

            IEditorPart part = findEditorForTarget(target);
            if (part == null) {
                PatchApplyResult opened = openTargetEditor(target);
                if (!opened.isSuccess()) return opened;
                part = waitForEditor(target, EDITOR_OPEN_TIMEOUT_MS);
            }
            if (part == null) {
                return PatchApplyResult.failure("No se encontró/abrió el editor RDi para " + target.displayName()
                        + ". Abre el miembro desde Remote Systems y vuelve a aplicar el patch.");
            }

            String baseHash = firstNonBlank(expectedBaseHash, target.baseHash);
            String encoding = firstNonBlank(target.encoding, target.ccsid);
            String label = "IBM i " + target.displayName();
            return applyToEditorPart(part, diff, saveAfterApply, baseHash, encoding, target.sourceType, label);
        } catch (Exception e) {
            return PatchApplyResult.failure("Error aplicando patch al target remoto IBM i: " + e.getMessage());
        }
    }

    public PatchApplyResult revertLastPatch() {
        if (lastBeforeContent == null) return PatchApplyResult.failure("No hay patch previo para revertir");
        try {
            IEditorPart part = lastPatchedEditor != null ? lastPatchedEditor : activeEditor();
            if (!(part instanceof ITextEditor)) return PatchApplyResult.failure("Editor de último patch no compatible");
            ITextEditor editor = (ITextEditor) part;
            IDocumentProvider provider = editor.getDocumentProvider();
            if (provider == null) return PatchApplyResult.failure("El editor no tiene document provider");
            IDocument document = provider.getDocument(editor.getEditorInput());
            if (document == null) return PatchApplyResult.failure("No se pudo obtener IDocument para revertir");
            document.set(lastBeforeContent);
            String restored = lastBeforeHash;
            lastBeforeContent = null;
            lastBeforeHash = null;
            lastPatchedEditor = null;
            return PatchApplyResult.success(document.get(), "Revert aplicado al buffer. Hash restaurado: "
                    + (restored == null ? "<desconocido>" : shortHash(restored)));
        } catch (Exception e) {
            return PatchApplyResult.failure("Error revirtiendo patch: " + e.getMessage());
        }
    }

    /** Ejecuta la lógica común de patch contra un IEditorPart ya resuelto. */
    private PatchApplyResult applyToEditorPart(IEditorPart part, String diff, boolean saveAfterApply,
            String expectedBaseHash, String encodingOrCcsid, String sourceType, String targetLabel) {
        if (!(part instanceof ITextEditor)) return PatchApplyResult.failure("El editor no implementa ITextEditor/LPEX editable: " + targetLabel);
        ITextEditor editor = (ITextEditor) part;
        IDocumentProvider provider = editor.getDocumentProvider();
        if (provider == null) return PatchApplyResult.failure("El editor no tiene document provider: " + targetLabel);
        IDocument document = provider.getDocument(editor.getEditorInput());
        if (document == null) return PatchApplyResult.failure("No se pudo obtener IDocument del editor: " + targetLabel);

        String current = document.get();
        String currentHash = CodexWorkspaceManager.sha256(current);
        if (expectedBaseHash != null && !expectedBaseHash.isBlank() && !expectedBaseHash.equalsIgnoreCase(currentHash)) {
            return PatchApplyResult.failure("Conflicto de base en " + targetLabel
                    + ": el editor cambió desde que Codex generó el patch. Hash esperado "
                    + shortHash(expectedBaseHash) + ", actual " + shortHash(currentHash)
                    + ". Pide a Codex regenerar/rebasear el diff.");
        }

        PatchApplyResult result = new DocumentPatchApplier().apply(current, diff);
        if (!result.isSuccess()) return result;

        EncodingPolicyValidator.ValidationResult validation = new EncodingPolicyValidator()
                .validate(result.getContent(), encodingOrCcsid,
                        preferences.getInt(PreferenceConstants.MAX_FIXED_FORMAT_LINE_LENGTH), sourceType);
        if (!validation.allowed) return PatchApplyResult.failure(validation.message);

        lastBeforeContent = current;
        lastBeforeHash = currentHash;
        lastPatchedEditor = part;
        document.set(result.getContent());
        if (saveAfterApply) saveWithConfirmation(part);

        String suffix = validation.warning ? " Advertencia: " + validation.message : "";
        return PatchApplyResult.success(result.getContent(), "Patch aplicado al buffer de " + targetLabel
                + ". Base previa: " + shortHash(currentHash) + "." + suffix);
    }

    private PatchApplyResult openTargetEditor(RemoteEditTarget target) {
        IBMiConnection connection = findConnection(target);
        if (connection == null) {
            return PatchApplyResult.failure("No se encontró una conexión RDi/RSE activa para abrir " + target.displayName()
                    + ". Conexión esperada: " + firstNonBlank(target.connectionHint, target.host, "<no indicada>"));
        }
        IbmiSourceMemberService.SourceMemberContent opened = new IbmiSourceMemberService()
                .openMemberInEditorSync(connection, target.library, target.sourceFile, target.member);
        if (!opened.success) return PatchApplyResult.failure(opened.message);
        if (opened.target != null) {
            target.connectionHint = firstNonBlank(target.connectionHint, opened.target.connectionHint);
            target.host = firstNonBlank(target.host, opened.target.host);
            target.sourceType = firstNonBlank(target.sourceType, opened.target.sourceType);
            target.encoding = firstNonBlank(target.encoding, opened.target.encoding);
            target.ccsid = firstNonBlank(target.ccsid, opened.target.ccsid);
        }
        return PatchApplyResult.success("", "Editor remoto abierto para " + target.displayName());
    }

    private IEditorPart waitForEditor(RemoteEditTarget target, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Display display = Display.getDefault();
        while (System.currentTimeMillis() < deadline) {
            IEditorPart part = findEditorForTarget(target);
            if (part != null) return part;
            try {
                if (display != null && !display.isDisposed() && Thread.currentThread() == display.getThread()) {
                    while (display.readAndDispatch()) {
                        // Drenamos eventos para que RDi termine de materializar el editor.
                    }
                }
                Thread.sleep(80L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return findEditorForTarget(target);
    }

    private IEditorPart findEditorForTarget(RemoteEditTarget target) {
        IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
        if (window == null || window.getActivePage() == null) return null;
        IWorkbenchPage page = window.getActivePage();
        IEditorPart active = page.getActiveEditor();
        if (matchesTarget(active, target)) return active;
        for (IEditorReference reference : page.getEditorReferences()) {
            IEditorPart part = reference.getEditor(false);
            if (matchesTarget(part, target)) return part;
        }
        return null;
    }

    private boolean matchesTarget(IEditorPart part, RemoteEditTarget target) {
        if (part == null || target == null || !target.isComplete()) return false;
        String title = safe(() -> part.getTitle());
        String tooltip = safe(() -> part.getTitleToolTip());
        String sourcePath = "";
        String name = "";
        String connection = "";
        if (part instanceof SystemTextEditor) {
            SystemTextEditor editor = (SystemTextEditor) part;
            sourcePath = string(editor.getInputProperty(SystemTextEditor.PROP_SRCPATH));
            name = string(editor.getInputProperty(SystemTextEditor.PROP_NAME));
            connection = string(editor.getInputProperty(SystemTextEditor.PROP_CONNECTION));
        }
        String searchable = normalize(title + " " + tooltip + " " + sourcePath + " " + name);
        boolean memberMatches = searchable.contains(normalize(target.member));
        boolean sourceMatches = searchable.contains(normalize(target.library + "/" + target.sourceFile))
                || searchable.contains(normalize(target.sourceFile))
                || searchable.contains(normalize(target.library + ".LIB/" + target.sourceFile + ".FILE"));
        boolean connectionMatches = connectionMatches(target, tooltip + " " + connection);
        return memberMatches && sourceMatches && connectionMatches;
    }

    private boolean connectionMatches(RemoteEditTarget target, String editorConnectionText) {
        String expected = normalize(firstNonBlank(target.connectionHint, target.host));
        if (expected.isBlank()) return true;
        String actual = normalize(editorConnectionText);
        if (actual.isBlank()) return true;
        return actual.contains(expected) || expected.contains(actual);
    }

    private IBMiConnection findConnection(RemoteEditTarget target) {
        IBMiConnection[] raw = IBMiConnection.getConnections();
        if (raw == null || raw.length == 0) return null;
        String expected = normalize(firstNonBlank(target.connectionHint, target.host));
        IBMiConnection fallback = null;
        for (IBMiConnection connection : raw) {
            if (connection == null) continue;
            if (fallback == null && safeConnected(connection)) fallback = connection;
            String info = normalize(safe(() -> connection.getConnectionName()) + " "
                    + safe(() -> connection.getHostName()) + " "
                    + safe(() -> connection.getProfileName()));
            if (!expected.isBlank() && info.contains(expected) && safeConnected(connection)) return connection;
        }
        return fallback;
    }

    private boolean safeConnected(IBMiConnection connection) {
        try { return connection.isConnected(); } catch (Throwable e) { return false; }
    }

    private void saveWithConfirmation(IEditorPart part) {
        if (!preferences.getBoolean(PreferenceConstants.ALLOW_DIRECT_REMOTE_SAVE)) {
            MessageDialog.openInformation(shell(), "Codex RDi", "La preferencia de guardado remoto directo está desactivada. El editor quedó dirty para revisión manual.");
            return;
        }
        boolean confirmed = MessageDialog.openConfirm(shell(), "Guardar en IBM i", "El patch ya fue aplicado al buffer. ¿Deseas guardar ahora en el servidor IBM i?");
        if (confirmed) part.doSave(new NullProgressMonitor());
    }

    private IEditorPart activeEditor() {
        IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
        if (window == null || window.getActivePage() == null) return null;
        return window.getActivePage().getActiveEditor();
    }

    private Shell shell() {
        Display display = Display.getDefault();
        return display == null ? null : display.getActiveShell();
    }

    private String shortHash(String hash) {
        if (hash == null || hash.isBlank()) return "<desconocido>";
        return hash.substring(0, Math.min(12, hash.length())) + "…";
    }

    private String normalize(String value) {
        if (value == null) return "";
        return value.toUpperCase(Locale.ROOT)
                .replace('\\', '/')
                .replace(".LIB", "")
                .replace(".FILE", "")
                .replace(".MBR", "")
                .replace(" ", "")
                .trim();
    }

    private String string(Object value) { return value == null ? "" : String.valueOf(value); }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return "";
    }

    private String safe(ThrowingString supplier) {
        try { return supplier.get(); } catch (Throwable e) { return ""; }
    }

    private interface ThrowingString { String get() throws Exception; }
}
