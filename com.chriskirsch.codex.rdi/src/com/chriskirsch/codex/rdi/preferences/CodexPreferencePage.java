package com.chriskirsch.codex.rdi.preferences;

import org.eclipse.jface.preference.BooleanFieldEditor;
import org.eclipse.jface.preference.DirectoryFieldEditor;
import org.eclipse.jface.preference.FieldEditorPreferencePage;
import org.eclipse.jface.preference.FileFieldEditor;
import org.eclipse.jface.preference.IntegerFieldEditor;
import org.eclipse.jface.preference.RadioGroupFieldEditor;
import org.eclipse.jface.preference.StringFieldEditor;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;

import com.chriskirsch.codex.rdi.Activator;

/** Página de preferencias del plugin. */
public class CodexPreferencePage extends FieldEditorPreferencePage implements IWorkbenchPreferencePage {
    public CodexPreferencePage() {
        super(GRID);
        setPreferenceStore(Activator.getDefault().getPreferenceStore());
        setDescription("Configuración de Codex para IBM RDi / LPEX / RSE");
    }

    @Override
    public void init(IWorkbench workbench) {
        // Eclipse llama este método al abrir preferencias; no se requiere estado adicional.
    }

    @Override
    protected void createFieldEditors() {
        FileFieldEditor codex = new FileFieldEditor(PreferenceConstants.CODEX_EXECUTABLE,
                "Ejecutable Codex:", getFieldEditorParent());
        codex.setEmptyStringAllowed(false);
        addField(codex);

        addField(new DirectoryFieldEditor(PreferenceConstants.WORKSPACE_ROOT,
                "Workspace local .codex-rdi:", getFieldEditorParent()));
        addField(new StringFieldEditor(PreferenceConstants.DEFAULT_MODEL,
                "Modelo por defecto:", getFieldEditorParent()));
        addField(new RadioGroupFieldEditor(PreferenceConstants.DEFAULT_REASONING_EFFORT,
                "Reasoning effort:", 3,
                new String[][] { { "Low", "low" }, { "Medium", "medium" }, { "High", "high" } },
                getFieldEditorParent(), true));
        addField(new RadioGroupFieldEditor(PreferenceConstants.DEFAULT_MODE,
                "Modo por defecto:", 3,
                new String[][] { { "Plan", "Plan" }, { "Chat", "Chat" }, { "Agent", "Agent" } },
                getFieldEditorParent(), true));
        addField(new RadioGroupFieldEditor(PreferenceConstants.AGENT_APPROVAL_POLICY,
                "Approval policy para Agent:", 3,
                new String[][] { { "On request", "on-request" }, { "Never", "never" }, { "On failure", "on-failure" } },
                getFieldEditorParent(), true));
        addField(new RadioGroupFieldEditor(PreferenceConstants.AGENT_SANDBOX_MODE,
                "Sandbox para Agent:", 2,
                new String[][] { { "Workspace write", "workspace-write" }, { "Read only", "read-only" } },
                getFieldEditorParent(), true));
        addField(new IntegerFieldEditor(PreferenceConstants.APP_SERVER_TIMEOUT_MS,
                "Timeout app-server (ms):", getFieldEditorParent()));
        addField(new IntegerFieldEditor(PreferenceConstants.MAX_FIXED_FORMAT_LINE_LENGTH,
                "Longitud máxima legacy/fixed-format:", getFieldEditorParent()));
        addField(new BooleanFieldEditor(PreferenceConstants.DEBUG_JSON_RPC,
                "Registrar JSON-RPC en diagnóstico", getFieldEditorParent()));
        addField(new BooleanFieldEditor(PreferenceConstants.REDACT_PROMPTS_IN_LOGS,
                "Redactar prompts en logs por defecto", getFieldEditorParent()));
        addField(new BooleanFieldEditor(PreferenceConstants.ALLOW_DIRECT_REMOTE_SAVE,
                "Permitir acción explícita Aplicar y guardar en IBM i", getFieldEditorParent()));
        addField(new BooleanFieldEditor(PreferenceConstants.ALLOW_NETWORK_ACCESS,
                "Permitir red desde Agent sandbox", getFieldEditorParent()));
    }
}


