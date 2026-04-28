# Diseño/ajustes 0.1.6 - UX, latencia e integración IBM i en vivo

Fecha: 27/04/2026  
Autor: ChrisKirsch / Codex

## Objetivo

Corregir los puntos detectados durante la prueba real en RDi:

1. Reducir la espera del primer chat.
2. Enviar con `Enter` y usar `Shift+Enter` para salto de línea.
3. Evitar truncamientos visuales al angostar el panel.
4. Hacer que Codex consulte IBM i mediante la conexión RDi/RSE abierta, no solo la cache local.
5. Acercar más la UI al concepto de panel lateral compacto.

## Cambios técnicos

- `CodexView.ensureServerAsync()` ahora hace prewarm del app-server y thread usando `client.ensureThread(...)`.
- `CodexView.createPrompt()` agrega un `KeyListener` para Enter/Shift+Enter.
- `CodexView` reorganiza toolbar/contexto/prompt/tabs con layouts de 1 o 2 columnas y `RowLayout` con wrap para botones.
- `ActiveEditorContextService.captureMetadataOnly()` obtiene metadata/conexión sin leer todo el documento activo.
- `IbmiObjectLookupService` consulta objetos IBM i usando `IBMiConnection.getConnections()` y `IBMiConnection.listObjects(...)`.
- `CodexView.sendPrompt()` detecta preguntas sobre bibliotecas/objetos y adjunta al prompt un bloque de contexto generado en vivo desde IBM i/RDi.

## Archivos principales

- `D:\PLUGIN-CODEX-RDI\com.chriskirsch.codex.rdi\src\com\chriskirsch\codex\rdi\views\CodexView.java`
- `D:\PLUGIN-CODEX-RDI\com.chriskirsch.codex.rdi\src\com\chriskirsch\codex\rdi\rdi\ActiveEditorContextService.java`
- `D:\PLUGIN-CODEX-RDI\com.chriskirsch.codex.rdi\src\com\chriskirsch\codex\rdi\rdi\IbmiObjectLookupService.java`
