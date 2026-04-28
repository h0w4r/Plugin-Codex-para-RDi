package com.chriskirsch.codex.rdi.codex;

import java.util.Map;

/** Listener de eventos crudos y semánticos del app-server. */
public interface CodexEventListener {
    default void onServerStarted() {}
    default void onServerStopped() {}
    default void onResponse(Map<String, Object> response) {}
    default void onNotification(String method, Map<String, Object> params, Map<String, Object> raw) {}
    default void onAgentTextDelta(String text) {}
    default void onPlanDelta(String text) {}
    default void onDiffUpdated(String diff) {}
    default void onAppServerStderr(String line) {}
    default void onError(String message, Throwable error) {}
}


