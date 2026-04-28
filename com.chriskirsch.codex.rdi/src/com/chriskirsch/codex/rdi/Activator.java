package com.chriskirsch.codex.rdi;

import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.ui.plugin.AbstractUIPlugin;
import org.osgi.framework.BundleContext;

import com.chriskirsch.codex.rdi.codex.CodexAppServerClient;
import com.chriskirsch.codex.rdi.preferences.PreferenceConstants;

/**
 * Activador OSGi del plugin Codex para IBM RDi.
 *
 * Centraliza el ciclo de vida del bundle y asegura que el proceso hijo
 * `codex app-server` se cierre cuando RDi descarga el plugin.
 */
public class Activator extends AbstractUIPlugin {
    public static final String PLUGIN_ID = "com.chriskirsch.codex.rdi";

    private static Activator plugin;
    private CodexAppServerClient sharedClient;

    @Override
    public void start(BundleContext context) throws Exception {
        super.start(context);
        plugin = this;
        initializeDefaults(getPreferenceStore());
    }

    @Override
    public void stop(BundleContext context) throws Exception {
        if (sharedClient != null) {
            sharedClient.stop();
            sharedClient = null;
        }
        plugin = null;
        super.stop(context);
    }

    public static Activator getDefault() {
        return plugin;
    }

    /**
     * Devuelve un cliente app-server compartido por instancia de RDi.
     */
    public synchronized CodexAppServerClient getSharedClient() {
        if (sharedClient == null) {
            sharedClient = new CodexAppServerClient(getPreferenceStore());
        }
        return sharedClient;
    }

    private void initializeDefaults(IPreferenceStore store) {
        store.setDefault(PreferenceConstants.CODEX_EXECUTABLE, "codex");
        store.setDefault(PreferenceConstants.DEFAULT_MODEL, "gpt-5.4");
        store.setDefault(PreferenceConstants.DEFAULT_REASONING_EFFORT, "medium");
        store.setDefault(PreferenceConstants.DEFAULT_MODE, "Plan");
        store.setDefault(PreferenceConstants.WORKSPACE_ROOT, "");
        store.setDefault(PreferenceConstants.APP_SERVER_TIMEOUT_MS, 30000);
        store.setDefault(PreferenceConstants.DEBUG_JSON_RPC, false);
        store.setDefault(PreferenceConstants.REDACT_PROMPTS_IN_LOGS, true);
        store.setDefault(PreferenceConstants.ALLOW_DIRECT_REMOTE_SAVE, false);
        store.setDefault(PreferenceConstants.MAX_FIXED_FORMAT_LINE_LENGTH, 100);
        store.setDefault(PreferenceConstants.AGENT_APPROVAL_POLICY, "on-request");
        store.setDefault(PreferenceConstants.AGENT_SANDBOX_MODE, "workspace-write");
        store.setDefault(PreferenceConstants.ALLOW_NETWORK_ACCESS, false);
    }
}


