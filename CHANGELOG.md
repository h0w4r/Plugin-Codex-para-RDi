# Changelog

## 0.2.0

- Se eleva la línea de versión a `0.2.0` porque ya cruza el umbral de integración editor/RSE con endurecimiento operativo.
- Nuevo `PatchRoutingPlanner`:
  - genera un plan por archivo de diff;
  - marca rutas `RESOLVED`, `AMBIGUOUS` o `UNRESOLVED`;
  - bloquea `Aplicar por archivo` si un slice del diff es ambiguo o no tiene target remoto compatible;
  - expone resumen de routing en `Diff Review` y `Diagnóstico`.
- `RemoteEditTarget.matchesDiffPath` ahora evita falsos positivos cuando el diff trae una biblioteca explícita distinta.
- `CodexView`:
  - usa el planificador de routing para aplicación multiarchivo;
  - muestra reporte de routing por diff;
  - mejora la cabecera para resistir paneles angostos sin truncar estado/hilo de forma agresiva.
- Verificación local automatizada:
  - nuevo runner `CodexRdiLocalTestRunner`;
  - pruebas para `DiffFileSplitter`, `DocumentPatchApplier`, `RemoteEditTarget`, `PatchRoutingPlanner` y `EncodingPolicyValidator`;
  - `scripts/verify-local.ps1` compila y ejecuta estas pruebas antes de empaquetar con Tycho.

## 0.1.9

- Routing multiarchivo de unified diff:
  - nuevo `DiffFileSplitter` y `DiffFileSlice` para separar patches por archivo sin depender del filesystem local;
  - `Diff Review` ahora muestra archivos/hunks detectados;
  - selector `Target patch` para elegir explícitamente el miembro IBM i/editor destino;
  - botón `Aplicar por archivo` para enrutar cada sección del diff al `RemoteEditTarget` compatible.
- Integración RSE/QSYS reforzada:
  - nuevo botón `＋ Selección RSE` para adjuntar recursos seleccionados en Remote Systems sin requerir que el editor esté activo;
  - si la selección es un miembro QSYS, se intenta leer contenido real vía `IBMiConnection`/RDi y se adjunta como contexto vivo;
  - los miembros seleccionados se registran como targets editables para patches posteriores.
- Mirrors por thread mejorados:
  - las fuentes leídas desde selección RSE se escriben en `remote-mirrors/` con metadata IBM i completa;
  - se conserva `library`, `sourcePhysicalFile`, `member`, `sourceType`, `host`, `connection`, `encoding/CCSID` y `baseHash`.
- `RemoteResourceDescriptor` ahora modela explícitamente `sourceFile`, `member` y `ccsid`.
- `RemoteEditTarget` ahora soporta `identityKey()`, `copy()` y matching de rutas de diff estilo `LIB/SRCFILE(MBR)`, `/QSYS.LIB/...` o nombre de miembro.
- Diagnóstico ampliado con lista de targets patch registrados y base hash resumido.

## 0.1.8

- Propagación de target remoto IBM i mediante `RemoteEditTarget` desde `IbmiObjectLookupService` / `IbmiSourceMemberService` hacia `CodexView`.
- `RdiEditorPatchService` ahora puede aplicar patches a un miembro IBM i específico, no solo al editor activo:
  - busca editores `SystemTextEditor` abiertos por biblioteca/source file/miembro;
  - abre el miembro con `IBMiConnection.getMember` + `ISystemEditableRemoteObject.open` si aún no está abierto;
  - aplica el diff al `IDocument` del editor RDi/LPEX correcto;
  - mantiene guardado remoto bajo confirmación explícita.
- `Diff Review` muestra el target remoto y usa el target al aceptar todo o aceptar hunk.
- Diagnóstico muestra target remoto actual, conexión/host, tipo fuente, encoding/CCSID y hash base.
- `ActiveEditorContextService` captura encoding/CCSID por propiedades RDi conocidas/reflexión de conexión.
- `EncodingPolicyValidator` reforzado:
  - mapeo de CCSID IBM i comunes a charsets Java (`37`, `500`, `1140..1149`, `1208`, etc.);
  - bloqueo de tabs en fuentes fixed-sensitive (`RPG`, `RPGLE`, `COBOL`, `DDS`, `PF`, `LF`);
  - bloqueo por longitud de línea y caracteres no representables en CCSID destino.
- Metadata de mirrors enriquecida con biblioteca, source physical file, host, encoding/CCSID y base hash.
- Se añadió `.gitignore` para excluir `target/`, `.compile-check/`, `.javac.args` y workspaces runtime.

## 0.1.7

- Se corrigió `scripts/verify-local.ps1`: ahora usa el `javac` de RDi, agrega `org.eclipse.rse.ui` al classpath y falla correctamente si `javac` devuelve error.
- Nueva consulta IBM i/RSE ampliada en `IbmiObjectLookupService`:
  - listar objetos/archivos de bibliotecas;
  - listar miembros de source physical files;
  - leer miembros con sintaxis `LIB/SRCFILE(MEMBER)` usando mirror temporal RDi;
  - solicitar apertura de miembros en LPEX/RDi.
- Nueva clase `IbmiSourceMemberService` para leer/abrir miembros fuente mediante `IBMiConnection.getMember` + `ISystemEditableRemoteObject`.
- UI de chat migrada a cards SWT dentro de `ScrolledComposite`, más cercana al mockup y más responsive que el transcript plano.
- `Diff Review` reforzado:
  - base hash asociado al turno;
  - validación de hash antes de aplicar;
  - aceptar todo;
  - aceptar hunk actual;
  - rechazar hunk actual;
  - rechazar todo;
  - resumen de hunks/base hash en la pestaña.
- Sandbox/approvals de Agent expuestos en preferencias:
  - `agentApprovalPolicy`;
  - `agentSandboxMode`;
  - `allowNetworkAccess`.
- Guard JSON-RPC básico para validar requests/notificaciones salientes antes de enviarlas al app-server.
- Healthcheck periódico de app-server con reconexión automática si el proceso muere.
- Diagnóstico ampliado con health summary, sandbox/approval/network y último base hash de diff.
- Seguridad local reforzada con `SensitiveFileFilter` ampliado y `WorkspaceIgnorePolicy` para `.gitignore`, `.codexignore` y `.rdi-codexignore`.
## 0.1.6

- Prewarm automático del `codex app-server` y creación anticipada de thread para reducir la latencia del primer chat.
- El prompt ahora envía con `Enter`; `Shift+Enter` conserva salto de línea.
- Layout más responsive para panel angosto: controles modelo/esfuerzo/modo en filas, contexto en chips con acciones envueltas, composer vertical y botones de diff/diagnóstico con wrap.
- Nueva integración real con IBM i vía APIs RDi/RSE/QSYS usando `IBMiConnection.listObjects`, sin depender solo de cache local del workspace.
- Detección de preguntas tipo “qué archivos/objetos hay en la biblioteca QGPL” y agregado automático de contexto IBM i consultado en vivo al prompt de Codex.
- Diagnóstico muestra la última consulta IBM i/RDi ejecutada.
## 0.1.5

- Rediseño visual de la vista `Codex` inspirado en el concepto entregado por Chris.
- Nuevo tema oscuro con acentos verdes semi oscuros/oscuros en lugar de morado/magenta.
- Cabecera con estado de hilo y `app-server` más visibles.
- Controles compactos para modelo, effort y modo.
- Barra de contexto con chips para editor activo y recursos RSE.
- Composer inferior con botón principal de envío.
- Transcript más legible con mensajes de sistema, usuario y Codex diferenciados.
- `Diff Review` y `Diagnóstico` estilizados con el mismo tema.
## 0.1.2

- Scaffolding PDE/Tycho para RDi 9.9.0.2.
- Vista Codex SWT/JFace con transcript, prompt, modos, modelo, reasoning effort, Diff Review y Diagnóstico.
- Cliente `codex app-server` por JSON-RPC/JSONL.
- Lifecycle local de proceso, `initialize`, `thread/start`, `turn/start` y eventos streaming.
- Compatibilidad Codex CLI mínima `0.125.0` con generación/validación de schemas.
- Integración RDi/LPEX/RSE para editor activo, selección, metadata remota/local y recursos RSE.
- Workspace `.codex-rdi` por thread, mirrors locales y metadata de origen IBM i/IFS.
- Parser unified diff, preview, apply al `IDocument`, dirty editor y revert último patch.
- Validación básica de formato/longitud y protección frente a archivos sensibles.
- Diagnóstico exportable ZIP.
- Update site p2 offline ZIP.





