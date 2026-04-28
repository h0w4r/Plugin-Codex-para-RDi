package com.chriskirsch.codex.rdi.codex;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Guard mínimo para requests JSON-RPC del app-server.
 *
 * No intenta reemplazar un validador JSON Schema completo, pero evita mandar
 * payloads obviamente incompatibles y deja diagnósticos accionables cuando el
 * protocolo local cambia.
 */
public final class JsonRpcProtocolGuard {
    private JsonRpcProtocolGuard() {}

    public static void validateClientRequest(String method, Map<String, Object> message) {
        List<String> errors = new ArrayList<>();
        if (method == null || method.isBlank()) errors.add("method vacío");
        if (!message.containsKey("id")) errors.add("id requerido");
        Object params = message.get("params");
        if (!(params instanceof Map)) errors.add("params debe ser objeto JSON");

        @SuppressWarnings("unchecked")
        Map<String, Object> p = params instanceof Map ? (Map<String, Object>) params : java.util.Collections.emptyMap();
        if ("turn/start".equals(method)) {
            require(p, errors, "threadId");
            require(p, errors, "input");
        } else if ("thread/start".equals(method)) {
            // cwd/model son opcionales, pero sandbox/approval deben existir para respetar el plan de seguridad.
            require(p, errors, "approvalPolicy");
        } else if ("initialize".equals(method)) {
            require(p, errors, "clientInfo");
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Request JSON-RPC inválido para " + method + ": " + String.join(", ", errors));
        }
    }

    public static void validateClientNotification(String method, Map<String, Object> message) {
        if (method == null || method.isBlank()) {
            throw new IllegalArgumentException("Notificación JSON-RPC con method vacío");
        }
        if (!message.containsKey("params")) {
            throw new IllegalArgumentException("Notificación JSON-RPC sin params: " + method);
        }
    }

    private static void require(Map<String, Object> params, List<String> errors, String key) {
        Object value = params.get(key);
        if (value == null || (value instanceof String && ((String) value).isBlank())) {
            errors.add(key + " requerido");
        }
    }
}
