package com.chriskirsch.codex.rdi.views;

import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CLabel;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.custom.ScrolledComposite;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.events.KeyAdapter;
import org.eclipse.swt.events.KeyEvent;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.layout.RowData;
import org.eclipse.swt.layout.RowLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.TabFolder;
import org.eclipse.swt.widgets.TabItem;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.part.ViewPart;

import com.chriskirsch.codex.rdi.Activator;
import com.chriskirsch.codex.rdi.codex.CodexAppServerClient;
import com.chriskirsch.codex.rdi.codex.CodexEventListener;
import com.chriskirsch.codex.rdi.diagnostics.DiagnosticService;
import com.chriskirsch.codex.rdi.diff.DiffFileSlice;
import com.chriskirsch.codex.rdi.diff.DiffFileSplitter;
import com.chriskirsch.codex.rdi.diff.PatchRoutingPlanner;
import com.chriskirsch.codex.rdi.diff.PatchApplyResult;
import com.chriskirsch.codex.rdi.preferences.PreferenceConstants;
import com.chriskirsch.codex.rdi.rdi.ActiveEditorContext;
import com.chriskirsch.codex.rdi.rdi.ActiveEditorContextService;
import com.chriskirsch.codex.rdi.rdi.IbmiObjectLookupService;
import com.chriskirsch.codex.rdi.rdi.RdiEditorPatchService;
import com.chriskirsch.codex.rdi.rdi.RemoteEditTarget;
import com.chriskirsch.codex.rdi.rdi.RemoteResourceDescriptor;
import com.chriskirsch.codex.rdi.rdi.RemoteResourceService;
import com.chriskirsch.codex.rdi.rdi.SensitiveFileFilter;
import com.chriskirsch.codex.rdi.workspace.CodexWorkspaceManager;
import com.chriskirsch.codex.rdi.workspace.RemoteMirrorMetadata;

/**
 * Vista principal de Codex dentro de RDi.
 *
 * La UI usa SWT/JFace puro para mantenerse compatible con RDi 9.9.0.2 y evita
 * dependencias visuales modernas que podrían no existir en el runtime IBM/Eclipse.
 */
public class CodexView extends ViewPart implements CodexEventListener {
    public static final String ID = "com.chriskirsch.codex.rdi.views.codexView";
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static CodexView lastInstance;

    private ScrolledComposite chatScroll;
    private Composite chatColumn;
    private StyledText currentAssistantText;
    private StyledText diffText;
    private StyledText diagnosticsText;
    private Text prompt;
    private Combo modeCombo;
    private Combo effortCombo;
    private Text modelText;
    private Label statusLabel;
    private Label threadLabel;
    private Composite contextChipContainer;
    private Combo patchTargetCombo;

    private Font titleFont;
    private Font monoFont;
    private Color bgColor;
    private Color panelColor;
    private Color panelAltColor;
    private Color cardColor;
    private Color inputColor;
    private Color textColor;
    private Color mutedTextColor;
    private Color accentColor;
    private Color accentSoftColor;
    private Color accentDarkColor;
    private Color errorColor;

    private IPreferenceStore preferences;
    private CodexAppServerClient client;
    private CodexWorkspaceManager workspaceManager;
    private DiagnosticService diagnosticService;
    private ActiveEditorContextService editorContextService;
    private RemoteResourceService remoteResourceService;
    private SensitiveFileFilter sensitiveFileFilter;
    private IbmiObjectLookupService ibmiLookupService;
    private RdiEditorPatchService patchService;
    private final DiffFileSplitter diffFileSplitter = new DiffFileSplitter();
    private final PatchRoutingPlanner patchRoutingPlanner = new PatchRoutingPlanner();
    private volatile String lastDiff;
    private volatile String lastTurnBaseHash;
    private volatile String lastDiffBaseHash;
    private volatile String lastAppServerStderr;
    private volatile String lastIbmiLookupSummary;
    private volatile String lastRoutingReport;
    private volatile RemoteEditTarget lastRemoteEditTarget;
    private volatile int appServerStderrCount;
    private final List<ContextAttachment> pendingContexts = new ArrayList<>();
    private final List<RemoteEditTarget> remoteEditTargets = new ArrayList<>();

    public CodexView() {
        lastInstance = this;
    }

    public static CodexView getLastInstance() {
        return lastInstance;
    }

    public static CodexView open() throws PartInitException {
        IWorkbenchPage page = PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage();
        return (CodexView) page.showView(ID);
    }

    @Override
    public void createPartControl(Composite parent) {
        lastInstance = this;
        preferences = Activator.getDefault().getPreferenceStore();
        client = Activator.getDefault().getSharedClient();
        client.addListener(this);
        workspaceManager = new CodexWorkspaceManager(preferences);
        diagnosticService = new DiagnosticService(preferences);
        editorContextService = new ActiveEditorContextService();
        remoteResourceService = new RemoteResourceService();
        sensitiveFileFilter = new SensitiveFileFilter();
        ibmiLookupService = new IbmiObjectLookupService();
        patchService = new RdiEditorPatchService(preferences);

        initTheme(parent.getDisplay());
        parent.setBackground(bgColor);
        GridLayout rootLayout = new GridLayout(1, false);
        rootLayout.marginWidth = 8;
        rootLayout.marginHeight = 8;
        rootLayout.verticalSpacing = 8;
        parent.setLayout(rootLayout);

        createToolbar(parent);
        createContextBar(parent);

        SashForm sash = new SashForm(parent, SWT.VERTICAL);
        sash.setBackground(bgColor);
        sash.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        createChatCards(sash);

        createTabs(sash);
        sash.setWeights(new int[] { 72, 28 });

        createPrompt(parent);

        appendSystemMessage("Codex RDi listo. Abre un fuente IBM i/RPGLE/CL/COBOL/DDS y usa 'Agregar editor'.");
        ensureServerAsync();
        scheduleHealthcheck();
        refreshDiagnostics();
    }

    private void createChatCards(Composite parent) {
        chatScroll = new ScrolledComposite(parent, SWT.BORDER | SWT.V_SCROLL);
        chatScroll.setBackground(cardColor);
        chatScroll.setExpandHorizontal(true);
        chatScroll.setExpandVertical(true);
        chatScroll.setAlwaysShowScrollBars(false);

        chatColumn = new Composite(chatScroll, SWT.NONE);
        chatColumn.setBackground(cardColor);
        GridLayout layout = new GridLayout(1, false);
        layout.marginWidth = 10;
        layout.marginHeight = 10;
        layout.verticalSpacing = 8;
        chatColumn.setLayout(layout);

        chatScroll.setContent(chatColumn);
        chatScroll.setMinSize(chatColumn.computeSize(SWT.DEFAULT, SWT.DEFAULT));
    }

    private void createToolbar(Composite parent) {
        Composite header = new Composite(parent, SWT.NONE);
        header.setBackground(bgColor);
        header.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        // Tres columnas: título flexible + acciones pequeñas. La segunda línea
        // deja estado e hilo visibles incluso con panel angosto.
        GridLayout headerLayout = new GridLayout(3, false);
        headerLayout.marginWidth = 0;
        headerLayout.marginHeight = 0;
        headerLayout.horizontalSpacing = 8;
        header.setLayout(headerLayout);

        Label title = label(header, "✦ Codex RDi", accentColor);
        title.setFont(titleFont);
        title.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Button newThread = new Button(header, SWT.PUSH);
        newThread.setText("＋ Nuevo hilo");
        styleButton(newThread, true);
        newThread.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
        newThread.addListener(SWT.Selection, e -> newThread());

        Button refresh = new Button(header, SWT.PUSH);
        refresh.setText("↻");
        refresh.setToolTipText("Actualizar diagnóstico");
        styleButton(refresh, false);
        refresh.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
        refresh.addListener(SWT.Selection, e -> refreshDiagnostics());

        threadLabel = label(header, "Hilo: <sin crear>", mutedTextColor);
        threadLabel.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, false, false));

        statusLabel = label(header, "● iniciando app-server", mutedTextColor);
        GridData statusData = new GridData(SWT.RIGHT, SWT.CENTER, true, false);
        statusData.horizontalSpan = 2;
        statusLabel.setLayoutData(statusData);

        Composite controls = card(parent, 2);
        controls.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        label(controls, "Modelo", mutedTextColor);
        modelText = new Text(controls, SWT.BORDER);
        styleText(modelText);
        GridData modelData = new GridData(SWT.FILL, SWT.CENTER, true, false);
        modelData.minimumWidth = 70;
        modelText.setLayoutData(modelData);
        modelText.setText(valueOrDefault(preferences.getString(PreferenceConstants.DEFAULT_MODEL), "gpt-5.5"));

        label(controls, "Esfuerzo", mutedTextColor);
        effortCombo = new Combo(controls, SWT.READ_ONLY);
        effortCombo.setItems(new String[] { "low", "medium", "high" });
        styleCombo(effortCombo);
        selectComboValue(effortCombo, valueOrDefault(preferences.getString(PreferenceConstants.DEFAULT_REASONING_EFFORT), "medium"));

        label(controls, "Modo", mutedTextColor);
        modeCombo = new Combo(controls, SWT.READ_ONLY);
        modeCombo.setItems(new String[] { "Chat", "Agent", "Plan" });
        styleCombo(modeCombo);
        selectComboValue(modeCombo, valueOrDefault(preferences.getString(PreferenceConstants.DEFAULT_MODE), "Plan"));
    }

    private void createContextBar(Composite parent) {
        Composite contextCard = card(parent, 1);
        contextCard.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Label title = label(contextCard, "Contexto", mutedTextColor);
        title.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, true, false));

        contextChipContainer = new Composite(contextCard, SWT.NONE);
        contextChipContainer.setBackground(panelColor);
        RowLayout chipsLayout = new RowLayout(SWT.HORIZONTAL);
        chipsLayout.marginLeft = 0;
        chipsLayout.marginRight = 0;
        chipsLayout.marginTop = 0;
        chipsLayout.marginBottom = 0;
        chipsLayout.spacing = 6;
        chipsLayout.wrap = true;
        contextChipContainer.setLayout(chipsLayout);
        contextChipContainer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Composite actions = buttonRow(contextCard);
        Button addEditor = new Button(actions, SWT.PUSH);
        addEditor.setText("＋ Agregar editor");
        styleButton(addEditor, false);
        addEditor.addListener(SWT.Selection, e -> addActiveEditorToPrompt());

        Button addSelection = new Button(actions, SWT.PUSH);
        addSelection.setText("＋ Selección RSE");
        addSelection.setToolTipText("Adjunta recursos seleccionados en Remote Systems; si es miembro fuente, intenta leer contenido real desde IBM i.");
        styleButton(addSelection, false);
        addSelection.addListener(SWT.Selection, e -> addRemoteSelectionToPrompt());

        Button clearContext = new Button(actions, SWT.PUSH);
        clearContext.setText("Limpiar");
        styleButton(clearContext, false);
        clearContext.addListener(SWT.Selection, e -> clearContextAttachments());

        updateContextLabel();
    }

    private void createPrompt(Composite parent) {
        Composite composer = card(parent, 1);
        composer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        prompt = new Text(composer, SWT.BORDER | SWT.MULTI | SWT.WRAP | SWT.V_SCROLL);
        styleText(prompt);
        GridData promptData = new GridData(SWT.FILL, SWT.FILL, true, false);
        promptData.heightHint = 62;
        prompt.setLayoutData(promptData);
        prompt.setMessage("Escribe tu mensaje... Enter envía, Shift+Enter agrega línea.");
        prompt.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                // Enter envía el mensaje; Shift+Enter conserva el salto de línea.
                if ((e.character == SWT.CR || e.keyCode == SWT.CR || e.keyCode == SWT.KEYPAD_CR)
                        && (e.stateMask & SWT.SHIFT) == 0) {
                    e.doit = false;
                    sendPrompt();
                }
            }
        });

        Button send = new Button(composer, SWT.PUSH);
        send.setText("Enviar ➜");
        styleButton(send, true);
        GridData sendData = new GridData(SWT.RIGHT, SWT.CENTER, false, false);
        sendData.widthHint = 96;
        send.setLayoutData(sendData);
        send.addListener(SWT.Selection, e -> sendPrompt());
    }

    private void createTabs(Composite parent) {
        TabFolder tabs = new TabFolder(parent, SWT.NONE);
        tabs.setBackground(bgColor);
        tabs.setForeground(textColor);
        tabs.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        TabItem diff = new TabItem(tabs, SWT.NONE);
        diff.setText("Diff Review");
        Composite diffPanel = card(tabs, 1);

        Composite targetRow = new Composite(diffPanel, SWT.NONE);
        targetRow.setBackground(diffPanel.getBackground());
        targetRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        GridLayout targetLayout = new GridLayout(2, false);
        targetLayout.marginWidth = 0;
        targetLayout.marginHeight = 0;
        targetLayout.horizontalSpacing = 8;
        targetRow.setLayout(targetLayout);
        label(targetRow, "Target patch", mutedTextColor);
        patchTargetCombo = new Combo(targetRow, SWT.READ_ONLY);
        styleCombo(patchTargetCombo);
        patchTargetCombo.setToolTipText("Selecciona el miembro IBM i/editor al que se aplicará el diff. Auto usa el target detectado.");
        patchTargetCombo.setItems(new String[] { "Auto / editor activo" });
        patchTargetCombo.select(0);

        diffText = new StyledText(diffPanel, SWT.BORDER | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL);
        diffText.setBackground(inputColor);
        diffText.setForeground(textColor);
        diffText.setFont(monoFont);
        diffText.setMargins(10, 8, 10, 8);
        diffText.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Composite diffActions = buttonRow(diffPanel);
        Button apply = new Button(diffActions, SWT.PUSH);
        apply.setText("Aceptar target");
        styleButton(apply, true);
        apply.addListener(SWT.Selection, e -> applyLastPatch(false));

        Button applyRouted = new Button(diffActions, SWT.PUSH);
        applyRouted.setText("Aplicar por archivo");
        applyRouted.setToolTipText("Para diffs multiarchivo: enruta cada sección al miembro IBM i que corresponda.");
        styleButton(applyRouted, false);
        applyRouted.addListener(SWT.Selection, e -> applyRoutedPatch(false));

        Button applyHunk = new Button(diffActions, SWT.PUSH);
        applyHunk.setText("Aceptar hunk");
        styleButton(applyHunk, false);
        applyHunk.setToolTipText("Aplica solo el hunk donde está el cursor en Diff Review.");
        applyHunk.addListener(SWT.Selection, e -> applySelectedHunk(false));

        Button applySave = new Button(diffActions, SWT.PUSH);
        applySave.setText("Aplicar y guardar");
        styleButton(applySave, false);
        applySave.addListener(SWT.Selection, e -> applyLastPatch(true));

        Button rejectHunk = new Button(diffActions, SWT.PUSH);
        rejectHunk.setText("Rechazar hunk");
        styleButton(rejectHunk, false);
        rejectHunk.addListener(SWT.Selection, e -> rejectSelectedHunk());

        Button rejectAll = new Button(diffActions, SWT.PUSH);
        rejectAll.setText("Rechazar todo");
        styleButton(rejectAll, false);
        rejectAll.addListener(SWT.Selection, e -> rejectAllPatches());

        Button revert = new Button(diffActions, SWT.PUSH);
        revert.setText("Revert último");
        styleButton(revert, false);
        revert.addListener(SWT.Selection, e -> revertLastPatch());

        Button copy = new Button(diffActions, SWT.PUSH);
        copy.setText("Copiar patch");
        styleButton(copy, false);
        copy.addListener(SWT.Selection, e -> copyLastPatch());
        diff.setControl(diffPanel);

        TabItem diagnostics = new TabItem(tabs, SWT.NONE);
        diagnostics.setText("Diagnóstico");
        Composite diagPanel = card(tabs, 1);
        diagnosticsText = new StyledText(diagPanel, SWT.BORDER | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.READ_ONLY);
        diagnosticsText.setBackground(inputColor);
        diagnosticsText.setForeground(textColor);
        diagnosticsText.setFont(monoFont);
        diagnosticsText.setMargins(10, 8, 10, 8);
        diagnosticsText.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Composite diagActions = buttonRow(diagPanel);
        Button refresh = new Button(diagActions, SWT.PUSH);
        refresh.setText("Actualizar diagnóstico");
        styleButton(refresh, false);
        refresh.addListener(SWT.Selection, e -> refreshDiagnostics());

        Button export = new Button(diagActions, SWT.PUSH);
        export.setText("Exportar ZIP");
        styleButton(export, false);
        export.addListener(SWT.Selection, e -> exportDiagnostics());
        diagnostics.setControl(diagPanel);
    }

    public void ensureServerAsync() {
        final String selectedMode = modeCombo.getText();
        final String selectedModel = modelText.getText();
        new Thread(() -> {
            try {
                Path diagnostics = workspaceManager.diagnostics("bootstrap");
                client.start(diagnostics);
                prewarmThread(selectedModel, selectedMode);
                diagnosticService.writeEnvironment(client.getThreadId(), client.getCompatibility());
                async(() -> setConnectionStatus("● app-server conectado", accentColor));
                refreshDiagnostics();
            } catch (Exception e) {
                onError("No se pudo iniciar codex app-server", e);
                async(() -> setConnectionStatus("● app-server con error", errorColor));
            }
        }, "codex-rdi-start").start();
    }

    private void scheduleHealthcheck() {
        Display display = Display.getDefault();
        if (display == null || display.isDisposed()) return;
        display.timerExec(15000, () -> {
            if (chatColumn == null || chatColumn.isDisposed()) return;
            try {
                if (client != null && !client.isRunning()) {
                    setConnectionStatus("● reconectando app-server", accentSoftColor);
                    ensureServerAsync();
                } else {
                    refreshDiagnostics();
                }
            } finally {
                scheduleHealthcheck();
            }
        });
    }

    private void prewarmThread(String selectedModel, String selectedMode) {
        try {
            async(() -> setConnectionStatus("● preparando hilo", accentSoftColor));
            Path bootstrap = workspaceManager.root().resolve("bootstrap-workspace");
            String threadId = client.ensureThread(bootstrap, selectedModel, selectedMode);
            updateThreadLabel(threadId);
            diagnosticService.writeEnvironment(threadId, client.getCompatibility());
        } catch (Exception e) {
            // El prewarm acelera el primer chat, pero no debe impedir que el usuario
            // use la vista; si falla, ensureThread() volverá a intentarlo al enviar.
            try {
                diagnosticService.appendLog(client == null ? null : client.getThreadId(),
                        "PREWARM_WARN " + e.getMessage());
            } catch (Exception ignored) {}
        }
    }

    public void addActiveEditorToPrompt() {
        ActiveEditorContext ctx = editorContextService.capture();
        if (ctx == null) {
            appendSystemMessage("No hay editor activo para agregar.");
            return;
        }
        if (isSensitiveContext(ctx.title) || isSensitiveContext(ctx.tooltip) || isSensitiveContext(ctx.name)) {
            appendSystemMessage("Contexto bloqueado por política de seguridad local: parece archivo sensible/oculto.");
            return;
        }
        addOrReplaceContext(ContextAttachment.editor(ctx));
        registerPatchTarget(remoteTargetFromEditorContext(ctx));
        List<RemoteResourceDescriptor> descriptors = remoteResourceService.captureSelectionMetadata();
        for (RemoteResourceDescriptor d : descriptors) {
            if (d != null && !isSensitiveContext(d.name) && !isSensitiveContext(d.absolutePath)) {
                addOrReplaceContext(ContextAttachment.remote(d));
                registerPatchTarget(remoteResourceService.toRemoteEditTarget(d));
            }
        }
        updateContextLabel();
        appendSystemMessage("Contexto agregado: " + contextTitle(ctx));
    }

    public void addRemoteSelectionToPrompt() {
        final List<RemoteResourceDescriptor> descriptors = remoteResourceService.captureSelectionMetadata();
        if (descriptors == null || descriptors.isEmpty()) {
            appendSystemMessage("No hay recursos RSE/QSYS seleccionados para adjuntar.");
            return;
        }
        appendSystemMessage("Leyendo selección RSE/QSYS desde RDi...");
        new Thread(() -> {
            List<ContextAttachment> attachments = new ArrayList<>();
            int readMembers = 0;
            for (RemoteResourceDescriptor descriptor : descriptors) {
                if (descriptor == null || isSensitiveContext(descriptor.name) || isSensitiveContext(descriptor.absolutePath)) {
                    continue;
                }
                RemoteEditTarget target = remoteResourceService.toRemoteEditTarget(descriptor);
                if (target != null && target.isComplete()) {
                    IbmiObjectLookupService.LookupResult lookup = ibmiLookupService.readTarget(target);
                    if (lookup.target != null) target = lookup.target;
                    if (target.baseHash == null && lookup.target != null) target.baseHash = lookup.target.baseHash;
                    String block = lookup.hasContext() ? lookup.contextBlock : descriptor.toPromptContext();
                    attachments.add(ContextAttachment.remoteSource(descriptor, block, target));
                    if (block.contains("<fuente_ibmi>")) readMembers++;
                } else {
                    attachments.add(ContextAttachment.remote(descriptor));
                }
            }
            final int addedMembers = readMembers;
            async(() -> {
                for (ContextAttachment attachment : attachments) {
                    addOrReplaceContext(attachment);
                    registerPatchTarget(attachment.remoteTarget);
                }
                updateContextLabel();
                refreshDiagnostics();
                appendSystemMessage("Selección RSE agregada: " + attachments.size()
                        + " recurso(s), " + addedMembers + " miembro(s) leído(s) en vivo.");
            });
        }, "codex-rdi-rse-selection").start();
    }

    public void sendPrompt() {
        // SWT exige que todo acceso a widgets/Workbench se haga desde el hilo UI.
        // Por eso tomamos snapshots aquí y el worker solo usa objetos Java simples.
        final String userText = prompt.getText();
        if (userText == null || userText.isBlank()) return;
        final String selectedMode = modeCombo.getText();
        final String selectedModel = modelText.getText();
        final String selectedEffort = effortCombo.getText();
        final List<ContextAttachment> contextSnapshot = snapshotContextAttachments();
        lastTurnBaseHash = baseHashForContext(contextSnapshot);
        replacePatchTargets(remoteTargetsForContexts(contextSnapshot));
        RemoteEditTarget contextTarget = firstPatchTarget();
        lastRemoteEditTarget = contextTarget;
        if (lastRemoteEditTarget != null) {
            if (lastTurnBaseHash == null || lastTurnBaseHash.isBlank()) lastTurnBaseHash = contextTarget.baseHash;
        }
        final ActiveEditorContext activeEditorMetadata = editorContextService.captureMetadataOnly();
        prompt.setText("");
        appendUserMessage(userText);
        appendAssistantHeader(selectedMode);
        new Thread(() -> {
            try {
                Path bootstrap = workspaceManager.root().resolve("bootstrap-workspace");
                if (!client.isRunning()) {
                    client.start(workspaceManager.diagnostics("bootstrap"));
                }
                String threadId = client.ensureThread(bootstrap, selectedModel, selectedMode);
                updateThreadLabel(threadId);
                Path cwd = workspaceManager.workspace(threadId);
                captureContextMirrors(threadId, contextSnapshot);
                IbmiObjectLookupService.LookupResult ibmiLookup = ibmiLookupService.resolveIfRequested(userText, activeEditorMetadata);
                if (ibmiLookup.requested) {
                    lastIbmiLookupSummary = ibmiLookup.summary;
                    if (ibmiLookup.target != null) {
                        lastRemoteEditTarget = ibmiLookup.target;
                        registerPatchTarget(ibmiLookup.target);
                        if (ibmiLookup.target.baseHash != null && !ibmiLookup.target.baseHash.isBlank()) {
                            lastTurnBaseHash = ibmiLookup.target.baseHash;
                        }
                    }
                    appendSystemMessage("Consulta IBM i/RDi: " + abbreviate(ibmiLookup.summary, 160));
                }
                String finalPrompt = buildModePrompt(userText, selectedMode, contextSnapshot,
                        ibmiLookup.hasContext() ? ibmiLookup.contextBlock : "");
                client.startTurn(threadId, finalPrompt, new ArrayList<Map<String, Object>>(),
                        cwd, selectedModel, selectedEffort, selectedMode);
                diagnosticService.writeEnvironment(threadId, client.getCompatibility());
                refreshDiagnostics();
            } catch (Exception e) {
                onError("No se pudo enviar prompt", e);
            }
        }, "codex-rdi-turn").start();
    }

    private void captureContextMirrors(String threadId, List<ContextAttachment> contexts) {
        if (contexts == null || contexts.isEmpty()) return;
        for (ContextAttachment context : contexts) {
            if (context == null) continue;
            if (context.editorContext != null) {
                captureActiveEditorMirror(threadId, context.editorContext);
            } else if (context.remoteTarget != null) {
                captureRemoteSourceMirror(threadId, context);
            }
        }
    }

    private void captureActiveEditorMirror(String threadId, ActiveEditorContext ctx) {
        try {
            if (ctx == null || ctx.content == null) return;
            RemoteMirrorMetadata meta = new RemoteMirrorMetadata();
            meta.originKind = ctx.remote ? "RSE_REMOTE_EDITOR" : "LOCAL_EDITOR";
            meta.connection = ctx.connection;
            meta.remotePath = ctx.sourcePath;
            meta.sourceType = ctx.sourceType;
            meta.member = ctx.name;
            meta.encoding = ctx.encoding;
            meta.ccsid = ctx.encoding;
            meta.baseHash = CodexWorkspaceManager.sha256(ctx.content);
            RemoteEditTarget target = remoteTargetFromEditorContext(ctx);
            if (target != null) {
                meta.host = target.host;
                meta.library = target.library;
                meta.sourcePhysicalFile = target.sourceFile;
            }
            workspaceManager.writeEditorMirror(threadId, ctx.title, ctx.content, meta);
        } catch (Exception e) {
            onError("No se pudo crear mirror del editor activo", e);
        }
    }

    private void captureRemoteSourceMirror(String threadId, ContextAttachment context) {
        try {
            if (context == null || context.remoteTarget == null) return;
            String content = extractTaggedContent(context.promptBlock, "fuente_ibmi");
            if (content == null) return;
            RemoteEditTarget target = context.remoteTarget;
            RemoteMirrorMetadata meta = new RemoteMirrorMetadata();
            meta.originKind = "RSE_SELECTED_SOURCE";
            meta.connection = target.connectionHint;
            meta.host = target.host;
            meta.library = target.library;
            meta.sourcePhysicalFile = target.sourceFile;
            meta.member = target.member;
            meta.sourceType = target.sourceType;
            meta.encoding = target.encoding;
            meta.ccsid = target.ccsid;
            meta.baseHash = CodexWorkspaceManager.sha256(content);
            workspaceManager.writeEditorMirror(threadId, target.displayName(), content, meta);
        } catch (Exception e) {
            onError("No se pudo crear mirror de la selección RSE", e);
        }
    }

    private String extractTaggedContent(String text, String tag) {
        if (text == null || tag == null || tag.isBlank()) return null;
        String open = "<" + tag + ">";
        String close = "</" + tag + ">";
        int start = text.indexOf(open);
        int end = text.indexOf(close);
        if (start < 0 || end <= start) return null;
        return text.substring(start + open.length(), end).replaceFirst("^\\R", "").replaceFirst("\\R$", "");
    }

    private String buildModePrompt(String userText, String mode, List<ContextAttachment> contexts, String ibmiLookupContext) {
        StringBuilder promptBuilder = new StringBuilder();
        if (contexts != null && !contexts.isEmpty()) {
            promptBuilder.append("Contexto adjunto explícitamente por el usuario desde IBM RDi/LPEX.\n");
            promptBuilder.append("Usa este contexto como referencia, pero no asumas guardado remoto automático.\n\n");
            for (ContextAttachment context : contexts) {
                promptBuilder.append("----- INICIO CONTEXTO: ").append(context.label).append(" -----\n");
                promptBuilder.append(context.promptBlock == null ? "" : context.promptBlock);
                if (!promptBuilder.toString().endsWith("\n")) promptBuilder.append('\n');
                promptBuilder.append("----- FIN CONTEXTO: ").append(context.label).append(" -----\n\n");
            }
        }
        if (ibmiLookupContext != null && !ibmiLookupContext.isBlank()) {
            promptBuilder.append(ibmiLookupContext);
        }
        if (lastRemoteEditTarget != null && lastRemoteEditTarget.isComplete()) {
            promptBuilder.append("Targets remotos IBM i disponibles para diffs propuestos:\n");
            for (RemoteEditTarget target : snapshotPatchTargets()) {
                promptBuilder.append("- Miembro: ").append(target.displayName())
                        .append(" | Conexión/host: ").append(valueOrDefault(target.connectionHint, target.host))
                        .append(" | Tipo: ").append(valueOrDefault(target.sourceType, "<desconocido>"))
                        .append(" | Encoding/CCSID: ").append(valueOrDefault(target.encoding, target.ccsid))
                        .append('\n');
            }
            promptBuilder.append("- Regla: si propones cambios, entrégalos como unified diff con rutas reconocibles; el plugin aplicará cada patch al IDocument correcto tras revisión.\n\n");
        }
        promptBuilder.append(userText);
        String enrichedUserText = promptBuilder.toString();
        if ("Plan".equalsIgnoreCase(mode)) {
            return "Trabaja en MODO PLAN: analiza, propone pasos y no modifiques archivos ni ejecutes acciones mutantes.\n\n" + enrichedUserText;
        }
        if ("Chat".equalsIgnoreCase(mode)) {
            return "Trabaja en MODO CHAT: responde y razona sin modificar archivos.\n\n" + enrichedUserText;
        }
        return "Trabaja en MODO AGENT dentro del workspace autorizado. Para fuentes IBM i, propone diffs; el plugin aplicará al editor RDi tras revisión.\n\n" + enrichedUserText;
    }

    public void newThread() {
        final String selectedMode = modeCombo.getText();
        final String selectedModel = modelText.getText();
        lastDiff = null;
        lastDiffBaseHash = null;
        lastTurnBaseHash = null;
        lastRemoteEditTarget = null;
        clearPatchTargets();
        if (diffText != null && !diffText.isDisposed()) diffText.setText("");
        updateThreadLabel("creando...");
        appendSystemMessage("Creando nuevo thread Codex...");
        refreshDiagnostics();
        new Thread(() -> {
            try {
                Path bootstrap = workspaceManager.root().resolve("bootstrap-workspace");
                if (!client.isRunning()) {
                    client.start(workspaceManager.diagnostics("bootstrap"));
                }
                String threadId = client.startNewThread(bootstrap, selectedModel, selectedMode);
                diagnosticService.writeEnvironment(threadId, client.getCompatibility());
                updateThreadLabel(threadId);
                appendSystemMessage("Nuevo thread Codex: " + shortThreadId(threadId));
                refreshDiagnostics();
            } catch (Exception e) {
                updateThreadLabel(client == null ? null : client.getThreadId());
                onError("No se pudo crear nuevo thread", e);
            }
        }, "codex-rdi-new-thread").start();
    }

    public void togglePlanMode() {
        modeCombo.setText("Plan".equals(modeCombo.getText()) ? "Agent" : "Plan");
        appendSystemMessage("Modo actual: " + modeCombo.getText());
    }

    public void applyLastPatch(boolean save) {
        String diff = lastDiff != null ? lastDiff : diffText.getText();
        if (diff == null || diff.isBlank()) {
            MessageDialog.openInformation(getSite().getShell(), "Codex RDi", "No hay patch para aplicar.");
            return;
        }
        RemoteEditTarget target = selectedPatchTarget();
        String effectiveDiff = diffForTarget(diff, target);
        if (effectiveDiff == null || effectiveDiff.isBlank()) {
            MessageDialog.openWarning(getSite().getShell(), "Patch no aplicado",
                    "El diff tiene varios archivos y ninguno coincide con el target seleccionado.");
            return;
        }
        PatchApplyResult result = target != null && target.isComplete()
                ? patchService.applyToRemoteTarget(effectiveDiff, save, firstNonBlank(target.baseHash, lastDiffBaseHash), target)
                : patchService.applyToActiveEditor(effectiveDiff, save, lastDiffBaseHash);
        appendSystemMessage("[Patch] " + result.getMessage());
        if (!result.isSuccess()) MessageDialog.openWarning(getSite().getShell(), "Patch no aplicado", result.getMessage());
    }

    public void applyRoutedPatch(boolean save) {
        String diff = lastDiff != null ? lastDiff : (diffText == null || diffText.isDisposed() ? "" : diffText.getText());
        if (diff == null || diff.isBlank()) {
            MessageDialog.openInformation(getSite().getShell(), "Codex RDi", "No hay patch para aplicar.");
            return;
        }
        PatchRoutingPlanner.RoutingPlan plan = patchRoutingPlanner.plan(diff, snapshotPatchTargets());
        lastRoutingReport = plan.toDisplayText();
        if (plan.total() <= 1) {
            applyLastPatch(save);
            return;
        }
        if (plan.hasBlockingIssues()) {
            String details = plan.toDisplayText();
            appendSystemMessage("[Patch routing] Bloqueado: " + plan.summary());
            MessageDialog.openWarning(getSite().getShell(), "Routing bloqueado",
                    "No se aplicó nada porque hay archivos ambiguos o sin target.\n\n" + details);
            refreshDiagnostics();
            return;
        }
        int ok = 0;
        List<String> failures = new ArrayList<>();
        for (PatchRoutingPlanner.Route route : plan.getRoutes()) {
            DiffFileSlice slice = route.getSlice();
            RemoteEditTarget target = route.getTarget();
            PatchApplyResult result = patchService.applyToRemoteTarget(slice.getDiffText(), save,
                    firstNonBlank(target.baseHash, lastDiffBaseHash), target);
            if (result.isSuccess()) ok++;
            else failures.add(slice.displayPath() + ": " + result.getMessage());
        }
        String summary = "Routing multiarchivo: " + ok + "/" + plan.total() + " aplicado(s).";
        if (!failures.isEmpty()) summary += " Fallos: " + String.join(" | ", failures);
        lastRoutingReport = plan.toDisplayText() + summary;
        appendSystemMessage("[Patch routing] " + summary);
        if (!failures.isEmpty()) MessageDialog.openWarning(getSite().getShell(), "Routing incompleto", summary);
        refreshDiagnostics();
    }

    public void applySelectedHunk(boolean save) {
        String hunkPatch = extractCurrentHunkPatch();
        if (hunkPatch == null || hunkPatch.isBlank()) {
            MessageDialog.openInformation(getSite().getShell(), "Codex RDi", "Coloca el cursor dentro de un hunk @@ en Diff Review.");
            return;
        }
        RemoteEditTarget target = selectedPatchTarget();
        PatchApplyResult result = target != null && target.isComplete()
                ? patchService.applyToRemoteTarget(hunkPatch, save, firstNonBlank(target.baseHash, lastDiffBaseHash), target)
                : patchService.applyToActiveEditor(hunkPatch, save, lastDiffBaseHash);
        appendSystemMessage("[Patch hunk] " + result.getMessage());
        if (!result.isSuccess()) MessageDialog.openWarning(getSite().getShell(), "Hunk no aplicado", result.getMessage());
    }

    public void rejectSelectedHunk() {
        if (diffText == null || diffText.isDisposed()) return;
        int[] range = currentHunkRange();
        if (range == null) {
            MessageDialog.openInformation(getSite().getShell(), "Codex RDi", "No hay hunk seleccionado para rechazar.");
            return;
        }
        String text = diffText.getText();
        String updated = text.substring(0, range[0]) + text.substring(range[1]);
        diffText.setText(updated);
        lastDiff = updated;
        appendSystemMessage("Hunk rechazado del Diff Review.");
    }

    public void rejectAllPatches() {
        lastDiff = null;
        lastDiffBaseHash = null;
        lastRoutingReport = null;
        lastRemoteEditTarget = null;
        clearPatchTargets();
        if (diffText != null && !diffText.isDisposed()) diffText.setText("");
        appendSystemMessage("Patch rechazado completo.");
    }

    public void revertLastPatch() {
        PatchApplyResult result = patchService.revertLastPatch();
        appendSystemMessage("[Revert] " + result.getMessage());
    }

    public void refreshDiagnostics() {
        async(() -> {
            StringBuilder sb = new StringBuilder();
            String currentThread = client.getThreadId();
            updateThreadLabel(currentThread);
            sb.append("Thread: ").append(currentThread == null ? "<sin crear; se crea al primer envío>" : currentThread).append('\n');
            sb.append("App-server vivo: ").append(client.isRunning()).append('\n');
            sb.append("Health: ").append(client.healthSummary()).append('\n');
            sb.append("Agent sandbox: ").append(preferences.getString(PreferenceConstants.AGENT_SANDBOX_MODE)).append('\n');
            sb.append("Agent approval: ").append(preferences.getString(PreferenceConstants.AGENT_APPROVAL_POLICY)).append('\n');
            sb.append("Network agent: ").append(preferences.getBoolean(PreferenceConstants.ALLOW_NETWORK_ACCESS)).append('\n');
            sb.append("Último base hash diff: ").append(lastDiffBaseHash == null ? "<no disponible>" : abbreviate(lastDiffBaseHash, 32)).append('\n');
            if (lastRoutingReport != null && !lastRoutingReport.isBlank()) {
                sb.append("Último routing diff:\n").append(abbreviate(lastRoutingReport, 1600)).append('\n');
            }
            sb.append("Stderr app-server no fatal: ").append(appServerStderrCount).append('\n');
            if (lastAppServerStderr != null && !lastAppServerStderr.isBlank()) {
                sb.append("Último stderr no fatal: ").append(abbreviate(lastAppServerStderr, 240)).append('\n');
            }
            if (lastIbmiLookupSummary != null && !lastIbmiLookupSummary.isBlank()) {
                sb.append("Última consulta IBM i/RDi: ").append(abbreviate(lastIbmiLookupSummary, 240)).append('\n');
            }
            if (lastRemoteEditTarget != null && lastRemoteEditTarget.isComplete()) {
                sb.append("Target remoto patch: ").append(lastRemoteEditTarget.displayName()).append('\n');
                sb.append("  Conexión/host: ").append(valueOrDefault(lastRemoteEditTarget.connectionHint, lastRemoteEditTarget.host)).append('\n');
                sb.append("  Tipo/encoding/CCSID: ")
                        .append(valueOrDefault(lastRemoteEditTarget.sourceType, "<desconocido>")).append(" / ")
                        .append(valueOrDefault(lastRemoteEditTarget.encoding, "<desconocido>")).append(" / ")
                        .append(valueOrDefault(lastRemoteEditTarget.ccsid, "<desconocido>")).append('\n');
                sb.append("  Base hash target: ").append(lastRemoteEditTarget.baseHash == null ? "<no disponible>" : abbreviate(lastRemoteEditTarget.baseHash, 32)).append('\n');
            }
            List<RemoteEditTarget> targets = snapshotPatchTargets();
            sb.append("Targets patch registrados: ").append(targets.size()).append('\n');
            for (RemoteEditTarget target : targets) {
                sb.append("  - ").append(target.displayName())
                        .append(" | base ").append(target.baseHash == null ? "<n/d>" : abbreviate(target.baseHash, 12))
                        .append(" | ").append(valueOrDefault(target.connectionHint, target.host))
                        .append('\n');
            }
            sb.append("Contextos adjuntos: ").append(pendingContexts.size()).append('\n');
            if (!pendingContexts.isEmpty()) {
                for (ContextAttachment context : pendingContexts) {
                    sb.append("  - ").append(context.label).append('\n');
                }
            }
            if (client.getCompatibility() != null) sb.append(client.getCompatibility().toDisplayString());
            if (diagnosticsText != null && !diagnosticsText.isDisposed()) diagnosticsText.setText(sb.toString());
        });
    }

    public void exportDiagnostics() {
        try {
            Path zip = diagnosticService.exportZip(client.getThreadId());
            MessageDialog.openInformation(getSite().getShell(), "Diagnóstico exportado", zip.toString());
        } catch (Exception e) {
            MessageDialog.openError(getSite().getShell(), "Error exportando diagnóstico", e.getMessage());
        }
    }

    @Override
    public void setFocus() {
        if (prompt != null && !prompt.isDisposed()) prompt.setFocus();
    }

    @Override
    public void dispose() {
        if (client != null) client.removeListener(this);
        if (lastInstance == this) lastInstance = null;
        disposeTheme();
        super.dispose();
    }

    @Override
    public void onServerStarted() {
        async(() -> setConnectionStatus("● app-server conectado", accentColor));
        appendSystemMessage("app-server conectado");
    }

    @Override
    public void onServerStopped() {
        async(() -> setConnectionStatus("● app-server detenido", mutedTextColor));
        appendSystemMessage("app-server detenido");
    }

    @Override
    public void onAgentTextDelta(String text) {
        appendTranscript(text);
    }

    @Override
    public void onPlanDelta(String text) {
        appendTranscript(text);
    }

    @Override
    public void onDiffUpdated(String diff) {
        lastDiff = diff;
        lastDiffBaseHash = lastTurnBaseHash;
        try {
            if (client.getThreadId() != null) workspaceManager.writePatch(client.getThreadId(), diff);
        } catch (Exception e) {
            onError("No se pudo persistir patch", e);
        }
        async(() -> {
            if (diffText != null && !diffText.isDisposed()) diffText.setText(diffReviewText(diff));
            updatePatchTargetCombo();
        });
    }

    @Override
    public void onNotification(String method, Map<String, Object> params, Map<String, Object> raw) {
        try {
            diagnosticService.appendLog(client.getThreadId(), method + " " + String.valueOf(params));
        } catch (Exception ignored) {}
        if (method != null && method.startsWith("thread/")) {
            refreshDiagnostics();
        }
    }

    @Override
    public void onAppServerStderr(String line) {
        // El app-server escribe trazas internas por stderr (por ejemplo MCP workers)
        // aunque el turno continúe correctamente. No las mostramos en el chat para
        // evitar falsos errores; quedan disponibles en Diagnóstico/Exportar ZIP.
        lastAppServerStderr = line;
        appServerStderrCount++;
        try {
            diagnosticService.appendLog(client == null ? null : client.getThreadId(), "APP_SERVER_STDERR " + line);
        } catch (Exception ignored) {}
        refreshDiagnostics();
    }

    @Override
    public void onError(String message, Throwable error) {
        appendTranscript("\n[Error] " + message + (error == null ? "" : ": " + error.getMessage()) + "\n", errorColor);
        try {
            diagnosticService.appendLog(client == null ? null : client.getThreadId(), "ERROR " + message + " " + (error == null ? "" : error.getMessage()));
        } catch (Exception ignored) {}
    }

    private void copyLastPatch() {
        String diff = lastDiff != null ? lastDiff : (diffText == null || diffText.isDisposed() ? "" : diffText.getText());
        if (diff == null || diff.isBlank()) return;
        Clipboard clipboard = new Clipboard(Display.getDefault());
        try {
            clipboard.setContents(new Object[] { diff }, new Transfer[] { TextTransfer.getInstance() });
            appendSystemMessage("Patch copiado al portapapeles.");
        } finally {
            clipboard.dispose();
        }
    }

    private String extractCurrentHunkPatch() {
        if (diffText == null || diffText.isDisposed()) return null;
        String text = diffText.getText();
        int[] range = currentHunkRange();
        if (range == null) return null;
        String header = diffHeaderFor(text, range[0]);
        return header + text.substring(range[0], range[1]);
    }

    private int[] currentHunkRange() {
        if (diffText == null || diffText.isDisposed()) return null;
        String text = diffText.getText();
        int caret = Math.max(0, Math.min(diffText.getCaretOffset(), text.length()));
        int start = text.lastIndexOf("\n@@ ", caret);
        if (start >= 0) start += 1;
        if (start < 0 && text.startsWith("@@ ")) start = 0;
        if (start < 0) return null;
        int next = text.indexOf("\n@@ ", start + 1);
        int nextFile = text.indexOf("\ndiff --git ", start + 1);
        int end = text.length();
        if (next >= 0) end = Math.min(end, next + 1);
        if (nextFile >= 0) end = Math.min(end, nextFile + 1);
        return new int[] { start, end };
    }

    private String diffHeaderFor(String diff, int hunkStart) {
        int fileStart = diff.lastIndexOf("\ndiff --git ", Math.max(0, hunkStart - 1));
        if (fileStart >= 0) fileStart += 1;
        if (fileStart < 0) fileStart = 0;
        int headerEnd = hunkStart;
        int firstHunk = diff.indexOf("@@ ", fileStart);
        if (firstHunk >= 0 && firstHunk < hunkStart) headerEnd = firstHunk;
        String header = diff.substring(fileStart, headerEnd);
        if (!header.contains("--- ") || !header.contains("+++ ")) {
            header = "--- a/editor\n+++ b/editor\n";
        }
        return header.endsWith("\n") ? header : header + "\n";
    }

    private String diffReviewText(String diff) {
        if (diff == null || diff.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("# Codex RDi Diff Review\n");
        sb.append("# Hunks: ").append(countHunks(diff)).append('\n');
        sb.append("# Base hash: ").append(lastDiffBaseHash == null ? "<no disponible>" : lastDiffBaseHash).append('\n');
        sb.append("# Target actual: ").append(lastRemoteEditTarget == null ? "editor activo" : lastRemoteEditTarget.displayName()).append('\n');
        List<DiffFileSlice> slices = diffFileSplitter.split(diff);
        sb.append("# Archivos en diff: ").append(slices.size()).append('\n');
        for (DiffFileSlice slice : slices) {
            sb.append("#   - ").append(slice.displayPath()).append(" (hunks: ").append(slice.getHunkCount()).append(")\n");
        }
        PatchRoutingPlanner.RoutingPlan plan = patchRoutingPlanner.planSlices(slices, snapshotPatchTargets());
        if (plan.total() > 0) {
            lastRoutingReport = plan.toDisplayText();
            sb.append("# ").append(plan.summary()).append('\n');
            for (PatchRoutingPlanner.Route route : plan.getRoutes()) {
                sb.append("#   ").append(route.describe()).append('\n');
            }
            if (plan.hasBlockingIssues()) {
                sb.append("# Routing requiere atención: hay archivos ambiguos o sin target.\n");
            }
        }
        sb.append("# Puedes aceptar target, aplicar por archivo, aceptar hunk, rechazar hunk o copiar el patch.\n\n");
        sb.append(diff);
        return sb.toString();
    }

    private int countHunks(String diff) {
        if (diff == null || diff.isBlank()) return 0;
        int count = 0;
        int from = 0;
        while (from >= 0 && from < diff.length()) {
            int index = diff.indexOf("@@ ", from);
            if (index < 0) break;
            count++;
            from = index + 3;
        }
        return count;
    }

    private void appendUserMessage(String userText) {
        async(() -> {
            currentAssistantText = null;
            createMessageCard("Tú", now(), abbreviate(userText, 3000), accentColor, textColor);
        });
    }

    private void appendAssistantHeader(String mode) {
        async(() -> currentAssistantText = createMessageCard("Codex (" + valueOrDefault(mode, "Chat") + ")", now(), "", accentSoftColor, textColor));
    }

    private void appendSystemMessage(String message) {
        async(() -> {
            currentAssistantText = null;
            createMessageCard("Sistema", now(), message, mutedTextColor, mutedTextColor);
        });
    }

    private void appendTranscript(String text) {
        appendTranscript(text, textColor);
    }

    private void appendTranscript(String text, Color color) {
        async(() -> {
            String safeText = text == null ? "" : text;
            if (currentAssistantText == null || currentAssistantText.isDisposed()) {
                currentAssistantText = createMessageCard("Codex", now(), "", accentSoftColor, textColor);
            }
            if (currentAssistantText == null || currentAssistantText.isDisposed()) return;
            int start = currentAssistantText.getCharCount();
            currentAssistantText.append(safeText);
            if (color != null && !color.isDisposed() && safeText.length() > 0) {
                currentAssistantText.setStyleRange(new StyleRange(start, safeText.length(), color, null));
            }
            layoutChat();
        });
    }

    private StyledText createMessageCard(String author, String time, String body, Color authorColor, Color bodyColor) {
        if (chatColumn == null || chatColumn.isDisposed()) return null;
        Composite card = new Composite(chatColumn, SWT.BORDER);
        card.setBackground(panelColor);
        GridLayout layout = new GridLayout(1, false);
        layout.marginWidth = 10;
        layout.marginHeight = 8;
        layout.verticalSpacing = 5;
        card.setLayout(layout);
        card.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));

        Composite meta = new Composite(card, SWT.NONE);
        meta.setBackground(panelColor);
        meta.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        GridLayout metaLayout = new GridLayout(2, false);
        metaLayout.marginWidth = 0;
        metaLayout.marginHeight = 0;
        meta.setLayout(metaLayout);

        Label who = label(meta, author == null ? "" : author, authorColor);
        who.setFont(titleFont);
        who.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Label when = label(meta, time == null ? "" : time, mutedTextColor);
        when.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));

        StyledText text = new StyledText(card, SWT.WRAP | SWT.READ_ONLY);
        text.setBackground(panelColor);
        text.setForeground(bodyColor == null ? textColor : bodyColor);
        text.setFont(monoFont);
        text.setMargins(0, 0, 0, 0);
        text.setText(body == null ? "" : body);
        GridData textData = new GridData(SWT.FILL, SWT.TOP, true, false);
        textData.minimumHeight = 24;
        text.setLayoutData(textData);
        layoutChat();
        return text;
    }

    private void layoutChat() {
        if (chatColumn == null || chatColumn.isDisposed() || chatScroll == null || chatScroll.isDisposed()) return;
        chatColumn.layout(true, true);
        chatScroll.setMinSize(chatColumn.computeSize(chatScroll.getClientArea().width, SWT.DEFAULT));
        chatScroll.setOrigin(0, Math.max(0, chatColumn.getSize().y));
    }

    private void async(Runnable runnable) {
        Display display = Display.getDefault();
        if (display == null || display.isDisposed()) return;
        display.asyncExec(() -> {
            try { runnable.run(); } catch (Exception ignored) {}
        });
    }

    private String abbreviate(String text, int max) {
        if (text == null || text.length() <= max) return text;
        return text.substring(0, max) + "...";
    }

    private String shortThreadId(String threadId) {
        if (threadId == null || threadId.length() <= 10) return String.valueOf(threadId);
        return threadId.substring(0, 8) + "…";
    }

    private String now() {
        return LocalTime.now().format(TIME_FORMAT);
    }

    private void addOrReplaceContext(ContextAttachment attachment) {
        if (attachment == null) return;
        for (int i = 0; i < pendingContexts.size(); i++) {
            if (Objects.equals(pendingContexts.get(i).key, attachment.key)) {
                pendingContexts.set(i, attachment);
                return;
            }
        }
        pendingContexts.add(attachment);
    }

    private List<ContextAttachment> snapshotContextAttachments() {
        return new ArrayList<>(pendingContexts);
    }

    private String baseHashForContext(List<ContextAttachment> contexts) {
        if (contexts == null) return null;
        for (ContextAttachment context : contexts) {
            if (context != null && context.editorContext != null && context.editorContext.content != null) {
                return CodexWorkspaceManager.sha256(context.editorContext.content);
            }
            if (context != null && context.remoteTarget != null && context.remoteTarget.baseHash != null) {
                return context.remoteTarget.baseHash;
            }
        }
        return null;
    }

    private List<RemoteEditTarget> remoteTargetsForContexts(List<ContextAttachment> contexts) {
        List<RemoteEditTarget> targets = new ArrayList<>();
        if (contexts == null) return targets;
        for (ContextAttachment context : contexts) {
            RemoteEditTarget target = remoteTargetFromEditorContext(context == null ? null : context.editorContext);
            if (target == null && context != null) target = context.remoteTarget;
            if (target != null && target.isComplete()) targets.add(target);
        }
        return targets;
    }

    /** Construye un descriptor remoto desde la metadata del editor LPEX/RSE activo. */
    private RemoteEditTarget remoteTargetFromEditorContext(ActiveEditorContext ctx) {
        if (ctx == null || !ctx.remote) return null;
        String sourcePath = ctx.sourcePath == null ? "" : ctx.sourcePath.replace('\\', '/');
        String library = null;
        String sourceFile = null;
        int slash = sourcePath.indexOf('/');
        if (slash > 0 && slash < sourcePath.length() - 1) {
            library = sourcePath.substring(0, slash);
            sourceFile = sourcePath.substring(slash + 1);
        }
        if ((library == null || sourceFile == null) && ctx.tooltip != null) {
            String tooltip = ctx.tooltip.replace('\\', '/');
            int colon = tooltip.indexOf(':');
            int openParen = tooltip.indexOf('(');
            String candidate = colon >= 0 && openParen > colon ? tooltip.substring(colon + 1, openParen).trim() : "";
            int tooltipSlash = candidate.indexOf('/');
            if (tooltipSlash > 0 && tooltipSlash < candidate.length() - 1) {
                library = candidate.substring(0, tooltipSlash);
                sourceFile = candidate.substring(tooltipSlash + 1);
            }
        }
        String member = valueOrDefault(ctx.name, ctx.title);
        if (library == null || sourceFile == null || member == null || member.isBlank()) return null;
        RemoteEditTarget target = new RemoteEditTarget();
        target.connectionHint = ctx.connection;
        target.host = hostFromTooltip(ctx.tooltip);
        target.library = library;
        target.sourceFile = sourceFile;
        target.member = member;
        target.sourceType = valueOrDefault(ctx.sourceType, ctx.language);
        target.encoding = ctx.encoding;
        target.ccsid = ctx.encoding;
        target.baseHash = ctx.content == null ? null : CodexWorkspaceManager.sha256(ctx.content);
        return target;
    }

    private String hostFromTooltip(String tooltip) {
        if (tooltip == null) return null;
        int colon = tooltip.indexOf(':');
        if (colon <= 0) return null;
        String host = tooltip.substring(0, colon).trim();
        return host.isBlank() ? null : host;
    }

    private void clearContextAttachments() {
        pendingContexts.clear();
        lastRemoteEditTarget = null;
        lastTurnBaseHash = null;
        clearPatchTargets();
        updateContextLabel();
        refreshDiagnostics();
        appendSystemMessage("Contexto limpiado.");
    }

    private void updateContextLabel() {
        if (contextChipContainer == null || contextChipContainer.isDisposed()) return;
        for (Control child : contextChipContainer.getChildren()) {
            child.dispose();
        }
        if (pendingContexts.isEmpty()) {
            CLabel empty = new CLabel(contextChipContainer, SWT.NONE);
            empty.setText("sin adjuntos");
            empty.setForeground(mutedTextColor);
            empty.setBackground(panelColor);
            empty.setLayoutData(new RowData());
        } else {
            for (ContextAttachment context : pendingContexts) {
                CLabel chip = new CLabel(contextChipContainer, SWT.BORDER);
                chip.setText(context.label);
                chip.setToolTipText(context.label);
                chip.setForeground(textColor);
                chip.setBackground(panelAltColor);
                chip.setLayoutData(new RowData());
            }
        }
        contextChipContainer.layout(true, true);
        if (contextChipContainer.getParent() != null) contextChipContainer.getParent().layout(true, true);
    }

    private static String contextTitle(ActiveEditorContext ctx) {
        if (ctx == null) return "<editor>";
        if (ctx.title != null && !ctx.title.isBlank()) return ctx.title;
        if (ctx.name != null && !ctx.name.isBlank()) return ctx.name;
        return "<editor>";
    }

    private boolean isSensitiveContext(String value) {
        return sensitiveFileFilter != null && sensitiveFileFilter.isSensitiveName(value);
    }

    private void updateThreadLabel(String threadId) {
        async(() -> {
            if (threadLabel == null || threadLabel.isDisposed()) return;
            if (threadId == null || threadId.isBlank()) {
                threadLabel.setText("Hilo: <sin crear>");
            } else if ("creando...".equals(threadId)) {
                threadLabel.setText("Hilo: creando...");
            } else {
                threadLabel.setText("Hilo: " + shortThreadId(threadId));
            }
            threadLabel.getParent().layout(true, true);
        });
    }

    private void setConnectionStatus(String text, Color color) {
        if (statusLabel == null || statusLabel.isDisposed()) return;
        statusLabel.setText(text == null ? "" : text);
        if (color != null && !color.isDisposed()) statusLabel.setForeground(color);
        statusLabel.getParent().layout(true, true);
    }

    private Composite card(Composite parent, int columns) {
        Composite composite = new Composite(parent, SWT.BORDER);
        composite.setBackground(panelColor);
        GridLayout layout = new GridLayout(columns, false);
        layout.marginWidth = 8;
        layout.marginHeight = 7;
        layout.horizontalSpacing = 8;
        layout.verticalSpacing = 7;
        composite.setLayout(layout);
        return composite;
    }

    private Composite buttonRow(Composite parent) {
        Composite row = new Composite(parent, SWT.NONE);
        row.setBackground(parent.getBackground());
        RowLayout layout = new RowLayout(SWT.HORIZONTAL);
        layout.marginLeft = 0;
        layout.marginRight = 0;
        layout.marginTop = 0;
        layout.marginBottom = 0;
        layout.spacing = 6;
        layout.wrap = true;
        row.setLayout(layout);
        row.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        return row;
    }

    private Label label(Composite parent, String text, Color foreground) {
        Label label = new Label(parent, SWT.NONE);
        label.setText(text == null ? "" : text);
        label.setBackground(parent.getBackground());
        if (foreground != null && !foreground.isDisposed()) label.setForeground(foreground);
        return label;
    }

    private void styleText(Text text) {
        text.setBackground(inputColor);
        text.setForeground(textColor);
    }

    private void styleCombo(Combo combo) {
        combo.setBackground(inputColor);
        combo.setForeground(textColor);
        GridData data = new GridData(SWT.FILL, SWT.CENTER, true, false);
        data.minimumWidth = 70;
        combo.setLayoutData(data);
    }

    private void styleButton(Button button, boolean primary) {
        button.setBackground(primary ? accentDarkColor : panelAltColor);
        button.setForeground(primary ? textColor : accentSoftColor);
    }

    private void selectComboValue(Combo combo, String value) {
        if (value != null) {
            String normalized = value.trim();
            for (String item : combo.getItems()) {
                if (item.equalsIgnoreCase(normalized)) {
                    combo.setText(item);
                    return;
                }
            }
        }
        if (combo.getItemCount() > 0) combo.select(0);
    }

    private String valueOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private String firstNonBlank(String... values) {
        if (values == null) return "";
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return "";
    }

    private void replacePatchTargets(List<RemoteEditTarget> targets) {
        synchronized (remoteEditTargets) {
            remoteEditTargets.clear();
            if (targets != null) {
                Map<String, RemoteEditTarget> unique = new LinkedHashMap<>();
                for (RemoteEditTarget target : targets) {
                    if (target != null && target.isComplete()) unique.put(target.identityKey(), target.copy());
                }
                remoteEditTargets.addAll(unique.values());
            }
        }
        updatePatchTargetCombo();
    }

    private void registerPatchTarget(RemoteEditTarget target) {
        if (target == null || !target.isComplete()) return;
        synchronized (remoteEditTargets) {
            for (int i = 0; i < remoteEditTargets.size(); i++) {
                if (Objects.equals(remoteEditTargets.get(i).identityKey(), target.identityKey())) {
                    remoteEditTargets.set(i, target.copy());
                    if (lastRemoteEditTarget == null) lastRemoteEditTarget = target.copy();
                    updatePatchTargetCombo();
                    return;
                }
            }
            remoteEditTargets.add(target.copy());
        }
        if (lastRemoteEditTarget == null) lastRemoteEditTarget = target.copy();
        updatePatchTargetCombo();
    }

    private void clearPatchTargets() {
        synchronized (remoteEditTargets) {
            remoteEditTargets.clear();
        }
        updatePatchTargetCombo();
    }

    private RemoteEditTarget firstPatchTarget() {
        synchronized (remoteEditTargets) {
            return remoteEditTargets.isEmpty() ? null : remoteEditTargets.get(0).copy();
        }
    }

    private List<RemoteEditTarget> snapshotPatchTargets() {
        synchronized (remoteEditTargets) {
            List<RemoteEditTarget> copy = new ArrayList<>();
            for (RemoteEditTarget target : remoteEditTargets) copy.add(target.copy());
            return copy;
        }
    }

    private void updatePatchTargetCombo() {
        async(() -> {
            if (patchTargetCombo == null || patchTargetCombo.isDisposed()) return;
            List<RemoteEditTarget> targets = snapshotPatchTargets();
            String selectedKey = null;
            int selectedIndex = patchTargetCombo.getSelectionIndex();
            if (selectedIndex > 0 && selectedIndex - 1 < targets.size()) {
                selectedKey = targets.get(selectedIndex - 1).identityKey();
            } else if (lastRemoteEditTarget != null) {
                selectedKey = lastRemoteEditTarget.identityKey();
            }
            String[] items = new String[targets.size() + 1];
            items[0] = "Auto / editor activo";
            int newSelection = 0;
            for (int i = 0; i < targets.size(); i++) {
                RemoteEditTarget target = targets.get(i);
                items[i + 1] = target.displayName();
                if (selectedKey != null && selectedKey.equals(target.identityKey())) newSelection = i + 1;
            }
            patchTargetCombo.setItems(items);
            patchTargetCombo.select(Math.max(0, Math.min(newSelection, items.length - 1)));
            patchTargetCombo.getParent().layout(true, true);
        });
    }

    private RemoteEditTarget selectedPatchTarget() {
        if (patchTargetCombo != null && !patchTargetCombo.isDisposed()) {
            int index = patchTargetCombo.getSelectionIndex();
            if (index > 0) {
                List<RemoteEditTarget> targets = snapshotPatchTargets();
                if (index - 1 < targets.size()) return targets.get(index - 1);
            }
        }
        return lastRemoteEditTarget == null ? null : lastRemoteEditTarget.copy();
    }

    private String diffForTarget(String diff, RemoteEditTarget target) {
        String clean = diffFileSplitter.stripReviewHeader(diff);
        if (target == null || !target.isComplete()) return clean;
        List<DiffFileSlice> slices = diffFileSplitter.split(clean);
        if (slices.size() <= 1) return clean;
        for (DiffFileSlice slice : slices) {
            if (target.matchesDiffPath(slice.getNewPath()) || target.matchesDiffPath(slice.getOldPath()) || target.matchesDiffPath(slice.displayPath())) {
                return slice.getDiffText();
            }
        }
        return null;
    }

    private void initTheme(Display display) {
        bgColor = new Color(display, 14, 18, 16);
        panelColor = new Color(display, 21, 29, 25);
        panelAltColor = new Color(display, 31, 51, 40);
        cardColor = new Color(display, 18, 24, 21);
        inputColor = new Color(display, 10, 15, 13);
        textColor = new Color(display, 224, 237, 229);
        mutedTextColor = new Color(display, 145, 165, 153);
        accentColor = new Color(display, 52, 211, 153);
        accentSoftColor = new Color(display, 134, 239, 172);
        accentDarkColor = new Color(display, 22, 101, 52);
        errorColor = new Color(display, 255, 138, 138);

        FontData base = display.getSystemFont().getFontData()[0];
        titleFont = new Font(display, base.getName(), Math.max(base.getHeight() + 1, 10), SWT.BOLD);
        monoFont = new Font(display, "Consolas", Math.max(base.getHeight(), 9), SWT.NORMAL);
    }

    private void disposeTheme() {
        dispose(titleFont);
        dispose(monoFont);
        dispose(bgColor);
        dispose(panelColor);
        dispose(panelAltColor);
        dispose(cardColor);
        dispose(inputColor);
        dispose(textColor);
        dispose(mutedTextColor);
        dispose(accentColor);
        dispose(accentSoftColor);
        dispose(accentDarkColor);
        dispose(errorColor);
    }

    private void dispose(Font font) {
        if (font != null && !font.isDisposed()) font.dispose();
    }

    private void dispose(Color color) {
        if (color != null && !color.isDisposed()) color.dispose();
    }

    /** Adjunto explícito del usuario: mantiene el prompt limpio y manda contexto oculto al turno. */
    private static final class ContextAttachment {
        final String key;
        final String label;
        final String promptBlock;
        final ActiveEditorContext editorContext;
        final RemoteEditTarget remoteTarget;

        private ContextAttachment(String key, String label, String promptBlock,
                ActiveEditorContext editorContext, RemoteEditTarget remoteTarget) {
            this.key = key;
            this.label = label;
            this.promptBlock = promptBlock;
            this.editorContext = editorContext;
            this.remoteTarget = remoteTarget;
        }

        static ContextAttachment editor(ActiveEditorContext ctx) {
            String title = contextTitle(ctx);
            String language = ctx.language == null || ctx.language.isBlank() ? "fuente" : ctx.language;
            String location = ctx.remote ? "remoto" : (ctx.local ? "local" : "editor");
            String key = "editor:" + (ctx.tooltip == null || ctx.tooltip.isBlank() ? title : ctx.tooltip);
            String label = title + " [" + language + ", " + location + "]";
            return new ContextAttachment(key, label, ctx.toPromptContext(), ctx, null);
        }

        static ContextAttachment remote(RemoteResourceDescriptor descriptor) {
            String name = descriptor.name == null || descriptor.name.isBlank() ? descriptor.absolutePath : descriptor.name;
            String key = "remote:" + (descriptor.absolutePath == null ? name : descriptor.absolutePath);
            String label = name + " [RSE]";
            return new ContextAttachment(key, label, descriptor.toPromptContext(), null, null);
        }

        static ContextAttachment remoteSource(RemoteResourceDescriptor descriptor, String promptBlock, RemoteEditTarget target) {
            String name = target == null ? (descriptor.name == null ? "<RSE>" : descriptor.name) : target.displayName();
            String key = "remote-source:" + name;
            String suffix = promptBlock != null && promptBlock.contains("<fuente_ibmi>") ? " [IBM i leído]" : " [RSE/QSYS]";
            String label = name + suffix;
            return new ContextAttachment(key, label, promptBlock, null, target);
        }
    }
}
