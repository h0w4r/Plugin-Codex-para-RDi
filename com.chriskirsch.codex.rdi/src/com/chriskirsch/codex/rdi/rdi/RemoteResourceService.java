package com.chriskirsch.codex.rdi.rdi;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;

import com.ibm.etools.iseries.services.qsys.api.IQSYSResource;
import com.ibm.etools.iseries.subsystems.qsys.api.IBMiConnection;

import org.eclipse.rse.subsystems.files.core.subsystems.IRemoteFile;
import org.eclipse.rse.subsystems.files.core.subsystems.IRemoteFileSubSystem;

/** Lee metadata y mirrors de recursos remotos seleccionados en RSE Navigator. */
public class RemoteResourceService {
    public List<RemoteResourceDescriptor> captureSelectionMetadata() {
        List<RemoteResourceDescriptor> descriptors = new ArrayList<>();
        IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
        if (window == null || window.getSelectionService() == null) return descriptors;
        ISelection selection = window.getSelectionService().getSelection();
        if (!(selection instanceof IStructuredSelection)) return descriptors;
        for (Object item : ((IStructuredSelection) selection).toArray()) {
            RemoteResourceDescriptor descriptor = describe(item);
            if (descriptor != null) descriptors.add(descriptor);
        }
        return descriptors;
    }

    public RemoteResourceDescriptor describe(Object item) {
        if (item == null) return null;
        IRemoteFile remoteFile = adapt(item, IRemoteFile.class);
        if (remoteFile != null) return describeRemoteFile(remoteFile);
        IQSYSResource qsys = adapt(item, IQSYSResource.class);
        if (qsys != null) return describeQsys(qsys);
        return null;
    }

    public Path downloadRemoteFile(IRemoteFile remoteFile, Path mirrorDir) throws Exception {
        Files.createDirectories(mirrorDir);
        IRemoteFileSubSystem subsystem = remoteFile.getParentRemoteFileSubSystem();
        String targetName = remoteFile.getName();
        subsystem.download(remoteFile, mirrorDir.toString(), targetName, new NullProgressMonitor());
        return mirrorDir.resolve(targetName);
    }

    public void uploadRemoteFile(IRemoteFile remoteFile, Path localFile) throws Exception {
        IRemoteFileSubSystem subsystem = remoteFile.getParentRemoteFileSubSystem();
        subsystem.upload(localFile.toString(), remoteFile, remoteFile.getName(), new NullProgressMonitor());
    }

    private RemoteResourceDescriptor describeRemoteFile(IRemoteFile file) {
        RemoteResourceDescriptor d = new RemoteResourceDescriptor();
        d.kind = "IRemoteFile";
        d.name = safe(() -> file.getName());
        d.absolutePath = safe(() -> file.getAbsolutePath());
        d.parentPath = safe(() -> file.getParentPath());
        d.encoding = safe(() -> file.getEncoding());
        d.readable = bool(() -> file.canRead());
        d.writable = bool(() -> file.canWrite());
        d.host = safe(() -> file.getHost() == null ? null : file.getHost().getAliasName());
        d.connection = d.host;
        return d;
    }

    private RemoteResourceDescriptor describeQsys(IQSYSResource resource) {
        RemoteResourceDescriptor d = new RemoteResourceDescriptor();
        d.kind = resource.getClass().getSimpleName();
        d.name = safe(() -> resource.getName());
        d.absolutePath = safe(() -> resource.getAbsoluteName());
        d.library = safe(() -> resource.getLibrary());
        d.type = safe(() -> resource.getType());
        d.subType = safe(() -> resource.getSubType());
        d.connection = connectionName(resource);
        d.host = hostName(resource);
        d.ccsid = connectionCcsid(resource);
        if (looksLikeMember(resource)) {
            // Un miembro QSYS necesita su source physical file padre para poder
            // convertirse en target editable: LIB/SPF(MBR).
            IQSYSResource parent = safeResource(() -> resource.getParent());
            d.member = d.name;
            d.sourceFile = parent == null ? null : safe(() -> parent.getName());
            d.type = "MEMBER";
        } else {
            d.sourceFile = d.name;
        }
        d.readable = true;
        d.writable = true;
        return d;
    }

    public RemoteEditTarget toRemoteEditTarget(RemoteResourceDescriptor descriptor) {
        if (descriptor == null || descriptor.member == null || descriptor.member.isBlank()) return null;
        if (descriptor.library == null || descriptor.library.isBlank()
                || descriptor.sourceFile == null || descriptor.sourceFile.isBlank()) {
            return null;
        }
        RemoteEditTarget target = new RemoteEditTarget();
        target.connectionHint = descriptor.connection;
        target.host = descriptor.host;
        target.library = descriptor.library;
        target.sourceFile = descriptor.sourceFile;
        target.member = descriptor.member;
        target.sourceType = descriptor.subType;
        target.encoding = descriptor.encoding;
        target.ccsid = descriptor.ccsid;
        return target;
    }

    @SuppressWarnings("unchecked")
    private <T> T adapt(Object item, Class<T> type) {
        if (type.isInstance(item)) return type.cast(item);
        Object adapted = Platform.getAdapterManager().getAdapter(item, type);
        return type.isInstance(adapted) ? (T) adapted : null;
    }

    private String safe(ThrowingString supplier) {
        try { return supplier.get(); } catch (Throwable e) { return null; }
    }

    private IQSYSResource safeResource(ThrowingResource supplier) {
        try { return supplier.get(); } catch (Throwable e) { return null; }
    }

    private boolean bool(ThrowingBoolean supplier) {
        try { return supplier.get(); } catch (Throwable e) { return false; }
    }

    private String connectionName(IQSYSResource resource) {
        try {
            IBMiConnection connection = IBMiConnection.getConnection(resource);
            return connection == null ? null : connection.getConnectionName();
        } catch (Throwable e) {
            return null;
        }
    }

    private String hostName(IQSYSResource resource) {
        try {
            IBMiConnection connection = IBMiConnection.getConnection(resource);
            return connection == null ? null : connection.getHostName();
        } catch (Throwable e) {
            return null;
        }
    }

    private String connectionCcsid(IQSYSResource resource) {
        try {
            IBMiConnection connection = IBMiConnection.getConnection(resource);
            return connection == null ? null : connection.getConnectionCCSID();
        } catch (Throwable e) {
            return null;
        }
    }

    private boolean looksLikeMember(IQSYSResource resource) {
        if (resource == null) return false;
        String className = resource.getClass().getName().toLowerCase();
        if (className.contains("member")) return true;
        return invokeObject(resource, "getNumberOfRecords") != null
                || invokeObject(resource, "getDateSaved") != null;
    }

    private Object invokeObject(Object target, String method) {
        if (target == null || method == null) return null;
        try {
            return target.getClass().getMethod(method).invoke(target);
        } catch (Throwable e) {
            return null;
        }
    }

    private interface ThrowingString { String get() throws Exception; }
    private interface ThrowingBoolean { boolean get() throws Exception; }
    private interface ThrowingResource { IQSYSResource get() throws Exception; }
}


