package com.chriskirsch.codex.rdi.rdi;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.IAdaptable;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.Platform;
import org.eclipse.rse.ui.view.ISystemEditableRemoteObject;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.PlatformUI;

import com.ibm.etools.iseries.subsystems.qsys.api.IBMiConnection;

/**
 * Acceso controlado a miembros fuente IBM i usando las conexiones RDi/RSE.
 *
 * No guarda cambios remotos. Para lectura usa el mismo mecanismo de objeto
 * editable remoto que RDi utiliza para crear el archivo temporal local antes de
 * abrir LPEX. Para escritura seguimos mediando por el editor/IDocument.
 */
public class IbmiSourceMemberService {
    private static final int BUFFER_SIZE = 8192;

    /** Resultado de lectura/apertura de un miembro fuente IBM i. */
    public static final class SourceMemberContent {
        public boolean success;
        public String message;
        public String library;
        public String sourceFile;
        public String member;
        public String sourceType;
        public String encoding;
        public String localPath;
        public String content;
        public RemoteEditTarget target;

        public static SourceMemberContent failure(String message) {
            SourceMemberContent result = new SourceMemberContent();
            result.success = false;
            result.message = message;
            return result;
        }
    }

    /**
     * Descarga un miembro mediante RSE y lee el archivo temporal local generado
     * por RDi. Si RDi no puede adaptar el miembro a editable, devuelve fallo
     * accionable sin inventar contenido.
     */
    public SourceMemberContent readMember(IBMiConnection connection, String library, String sourceFile, String member) {
        try {
            Object remoteMember = connection.getMember(library, sourceFile, member, new NullProgressMonitor());
            ISystemEditableRemoteObject editable = editableRemoteObject(remoteMember);
            if (editable == null) {
                return SourceMemberContent.failure("RDi no entregó un ISystemEditableRemoteObject para "
                        + library + "/" + sourceFile + "(" + member + "). Abre el miembro una vez desde RSE y vuelve a intentar.");
            }

            boolean downloaded = editable.download(new NullProgressMonitor());
            if (!downloaded) {
                return SourceMemberContent.failure("RDi no pudo descargar el mirror temporal de "
                        + library + "/" + sourceFile + "(" + member + ").");
            }

            IFile local = editable.getLocalResource();
            if (local == null || !local.exists()) {
                return SourceMemberContent.failure("RDi descargó el miembro pero no expuso IFile local para lectura.");
            }

            SourceMemberContent result = new SourceMemberContent();
            result.success = true;
            result.library = library;
            result.sourceFile = sourceFile;
            result.member = member;
            result.sourceType = safeInvoke(remoteMember, "getSubType");
            result.encoding = firstNonBlank(safeInvoke(remoteMember, "getEncoding"), safeInvoke(connection, "getConnectionCCSID"));
            result.localPath = local.getLocation() == null ? local.getFullPath().toString() : local.getLocation().toOSString();
            result.content = readText(local, result.encoding);
            result.target = toTarget(connection, result);
            result.message = "Miembro leído desde mirror temporal RDi: " + result.localPath;
            return result;
        } catch (Exception e) {
            return SourceMemberContent.failure("No se pudo leer " + library + "/" + sourceFile + "(" + member + "): " + e.getMessage());
        }
    }

    /** Abre el miembro en LPEX/RDi para que cualquier patch posterior toque el IDocument. */
    public SourceMemberContent openMemberInEditor(IBMiConnection connection, String library, String sourceFile, String member) {
        try {
            Object remoteMember = connection.getMember(library, sourceFile, member, new NullProgressMonitor());
            ISystemEditableRemoteObject editable = editableRemoteObject(remoteMember);
            if (editable == null) {
                return SourceMemberContent.failure("No se pudo adaptar el miembro a editor remoto RDi.");
            }
            Display display = Display.getDefault();
            display.asyncExec(() -> {
                try {
                    Shell shell = PlatformUI.getWorkbench().getActiveWorkbenchWindow() == null
                            ? null
                            : PlatformUI.getWorkbench().getActiveWorkbenchWindow().getShell();
                    editable.open(shell, false);
                } catch (Throwable ignored) {
                    // La apertura de editor no debe tumbar el turno de chat.
                }
            });
            SourceMemberContent result = new SourceMemberContent();
            result.success = true;
            result.library = library;
            result.sourceFile = sourceFile;
            result.member = member;
            result.target = toTarget(connection, result);
            result.message = "Solicitud de apertura enviada a RDi/LPEX.";
            return result;
        } catch (Exception e) {
            return SourceMemberContent.failure("No se pudo abrir miembro en editor: " + e.getMessage());
        }
    }

    /**
     * Variante síncrona para acciones de UI: intenta abrir el editor en el hilo
     * SWT actual. Es útil antes de aplicar un patch a un miembro que aún no está
     * abierto.
     */
    public SourceMemberContent openMemberInEditorSync(IBMiConnection connection, String library, String sourceFile, String member) {
        try {
            Object remoteMember = connection.getMember(library, sourceFile, member, new NullProgressMonitor());
            ISystemEditableRemoteObject editable = editableRemoteObject(remoteMember);
            if (editable == null) {
                return SourceMemberContent.failure("No se pudo adaptar el miembro a editor remoto RDi.");
            }
            Shell shell = PlatformUI.getWorkbench().getActiveWorkbenchWindow() == null
                    ? null
                    : PlatformUI.getWorkbench().getActiveWorkbenchWindow().getShell();
            editable.open(shell, false);
            SourceMemberContent result = new SourceMemberContent();
            result.success = true;
            result.library = library;
            result.sourceFile = sourceFile;
            result.member = member;
            result.sourceType = safeInvoke(remoteMember, "getSubType");
            result.encoding = firstNonBlank(safeInvoke(remoteMember, "getEncoding"), safeInvoke(connection, "getConnectionCCSID"));
            result.target = toTarget(connection, result);
            result.message = "Miembro abierto o solicitado en RDi/LPEX.";
            return result;
        } catch (Exception e) {
            return SourceMemberContent.failure("No se pudo abrir miembro en editor: " + e.getMessage());
        }
    }

    private RemoteEditTarget toTarget(IBMiConnection connection, SourceMemberContent content) {
        RemoteEditTarget target = new RemoteEditTarget();
        target.connectionHint = firstNonBlank(safeInvoke(connection, "getConnectionName"), safeInvoke(connection, "getHostName"), safeInvoke(connection, "getProfileName"));
        target.host = safeInvoke(connection, "getHostName");
        target.library = content.library;
        target.sourceFile = content.sourceFile;
        target.member = content.member;
        target.sourceType = content.sourceType;
        target.encoding = content.encoding;
        target.ccsid = safeInvoke(connection, "getConnectionCCSID");
        target.localMirrorPath = content.localPath;
        if (content.content != null) {
            target.baseHash = com.chriskirsch.codex.rdi.workspace.CodexWorkspaceManager.sha256(content.content);
        }
        return target;
    }

    private ISystemEditableRemoteObject editableRemoteObject(Object remoteMember) {
        if (remoteMember == null) return null;
        if (remoteMember instanceof ISystemEditableRemoteObject) {
            return (ISystemEditableRemoteObject) remoteMember;
        }
        Object adapted = Platform.getAdapterManager().getAdapter(remoteMember, ISystemEditableRemoteObject.class);
        if (adapted instanceof ISystemEditableRemoteObject) {
            return (ISystemEditableRemoteObject) adapted;
        }
        if (remoteMember instanceof IAdaptable) {
            Object fromAdaptable = ((IAdaptable) remoteMember).getAdapter(ISystemEditableRemoteObject.class);
            if (fromAdaptable instanceof ISystemEditableRemoteObject) {
                return (ISystemEditableRemoteObject) fromAdaptable;
            }
        }
        return null;
    }

    private String readText(IFile file, String encoding) throws Exception {
        try (java.io.InputStream in = file.getContents(true)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            Charset charset = charsetFromEncoding(encoding);
            return new String(out.toByteArray(), charset);
        }
    }

    private Charset charsetFromEncoding(String encoding) {
        if (encoding == null || encoding.isBlank()) return StandardCharsets.UTF_8;
        try {
            // RDi suele exponer CCSID numérico o textos como "CCSID 37 - USA".
            Charset resolved = EncodingPolicyValidator.charsetFromEncoding(encoding);
            if (resolved != null) return resolved;
            return Charset.forName(encoding);
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    private String safeInvoke(Object target, String method) {
        if (target == null) return null;
        try {
            Object value = target.getClass().getMethod(method).invoke(target);
            return value == null ? null : String.valueOf(value);
        } catch (Throwable e) {
            return null;
        }
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }
}
