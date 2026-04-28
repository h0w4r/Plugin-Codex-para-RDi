# Implementación técnica — Codex para IBM RDi 9.9.0.2

## Alcance implementado en 0.2.0

La versión `0.2.0` entrega un plugin Eclipse/RDi empaquetable como update site p2 offline ZIP. La integración usa `codex app-server` como proceso hijo y conecta la UI SWT/JFace con RDi/LPEX/RSE, incluyendo consultas IBM i en vivo para objetos y miembros, lectura de selección RSE/QSYS, routing multiarchivo endurecido de diffs y aplicación de patches sobre el miembro remoto correcto.

## Componentes principales

| Área | Clases / archivos | Función |
|---|---|---|
| UI | `com.chriskirsch.codex.rdi.views.CodexView` | Vista lateral Codex, cards de chat, prompt, modo, modelo, reasoning effort, Diff Review y Diagnóstico. |
| Backend Codex | `CodexAppServerClient`, `CodexCliCompatibility`, `JsonRpcProtocolGuard`, `CodexCliLocator`, `CodexCommandLine`, `Json` | Lifecycle de `codex app-server`, JSON-RPC/JSONL, versionado, schemas, guard básico y eventos streaming. |
| RDi/LPEX/RSE | `ActiveEditorContextService`, `RemoteResourceService`, `RdiEditorPatchService`, `RemoteEditTarget`, `RemoteResourceDescriptor` | Lectura de editor activo, metadatos `SystemTextEditor`, recursos RSE/QSYS, target remoto IBM i y aplicación de patches al `IDocument` correcto. |
| IBM i/QSYS | `IbmiObjectLookupService`, `IbmiSourceMemberService` | Listado de bibliotecas/objetos/miembros, lectura de miembro fuente con mirror temporal RDi y apertura en LPEX. |
| Seguridad local | `SensitiveFileFilter`, `WorkspaceIgnorePolicy` | Bloqueo de adjuntos sensibles y soporte base para `.gitignore`, `.codexignore`, `.rdi-codexignore`. |
| IBM i/formatos | `EncodingPolicyValidator`, `RemoteMirrorMetadata`, `CodexWorkspaceManager` | Metadata de origen remoto/local, mirrors por thread, hash base y validación básica de longitud/formato. |
| Diffs | `UnifiedDiffParser`, `DiffFileSplitter`, `DiffFileSlice`, `PatchRoutingPlanner`, `DocumentPatchApplier`, `FilePatch`, `Hunk`, `PatchApplyResult` | Parser unified diff, división multiarchivo, plan de routing por target, bloqueo de ambiguos/no resueltos, aplicación/reversión controlada y soporte de hunk individual desde UI. |
| Diagnóstico | `DiagnosticService` | Logs redactados, metadata de entorno, sandbox/approval, health summary y export ZIP. |
| Pruebas locales | `com.chriskirsch.codex.rdi.tests.CodexRdiLocalTestRunner`, `scripts/verify-local.ps1` | Runner sin JUnit para validar clases puras de diff/routing/encoding antes del build Tycho. |
| Empaquetado | `pom.xml`, `.target`, `feature.xml`, `category.xml` | Build Tycho y update site offline ZIP. |

## Flujo runtime

1. Al abrir la vista `Codex`, el plugin valida `codex --version`, `codex app-server --help` y genera schemas si el CLI lo permite.
2. Lanza `codex app-server`, ejecuta `initialize` / `initialized` y hace prewarm de thread.
3. El usuario puede adjuntar el editor activo RDi/LPEX, adjuntar selección RSE/QSYS o consultar IBM i por lenguaje natural.
4. Para preguntas como `qué archivos hay en QGPL`, `IbmiObjectLookupService` usa `IBMiConnection.listObjects`.
5. Para preguntas como `lista miembros de QDDSSRC en CEHP1`, usa `IBMiConnection.listMembers`.
6. Para preguntas como `lee CEHP1/QDDSSRC(TESTING.PF)`, usa `IBMiConnection.getMember` + `ISystemEditableRemoteObject.download` y lee el mirror temporal RDi.
7. Los turnos se envían a Codex con contexto explícito y sandbox/approval según modo.
8. Los diffs llegan a `Diff Review`; se asocia `baseHash` del contexto usado por Codex y se dividen por archivo con `DiffFileSplitter`.
9. Antes de aplicar, `RdiEditorPatchService` compara el hash actual del `IDocument` contra el hash base.
10. Si existe `RemoteEditTarget`, localiza o abre el editor LPEX/RSE correspondiente al miembro IBM i.
11. La aplicación modifica el buffer del editor y deja dirty; guardar en IBM i requiere acción/preferencia explícita.
12. Si el diff contiene varios archivos, `PatchRoutingPlanner` calcula un plan por `DiffFileSlice`.
13. `Aplicar por archivo` solo modifica buffers si todos los slices están resueltos contra exactamente un `RemoteEditTarget`; los ambiguos/no resueltos se bloquean y quedan visibles en `Diff Review`/`Diagnóstico`.

## Compatibilidad Codex CLI

La clase `CodexCliCompatibility` valida:

- versión mínima `0.125.0`;
- disponibilidad de `codex app-server`;
- generación de schemas con `generate-json-schema` y `generate-ts`;
- presencia de métodos críticos: `initialize`, `thread/start`, `turn/start`, `skills/list`;
- presencia de notificaciones críticas: `item/agentMessage/delta`, `item/plan/delta`, `turn/diff/updated`, `turn/plan/updated`.

`JsonRpcProtocolGuard` añade validación estructural mínima antes de enviar requests/notificaciones salientes.

## Seguridad local y control IBM i

- Codex trabaja sobre mirrors locales y no escribe directamente en IBM i.
- Los cambios se aplican primero al buffer del editor RDi/LPEX correcto, identificado por `RemoteEditTarget` cuando existe.
- No hay guardado automático por defecto.
- `Aplicar y guardar` exige confirmación adicional y preferencia habilitada.
- Se bloquean adjuntos sensibles con `SensitiveFileFilter`.
- Existe `WorkspaceIgnorePolicy` para respetar exclusiones locales.
- Los logs redactan patrones básicos de secretos.

## Artefacto de build

Después de `scripts\verify-local.ps1` o `mvnw.cmd clean verify`:

```text
D:\PLUGIN-CODEX-RDI\com.chriskirsch.codex.rdi.repository\target\com.chriskirsch.codex.rdi.repository-0.2.0-SNAPSHOT.zip
```
