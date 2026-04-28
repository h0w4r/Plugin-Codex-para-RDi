# Validación manual en IBM RDi

## Build local

```powershell
cd D:\PLUGIN-CODEX-RDI
.\mvnw.cmd clean verify
```

Validación adicional con `javac` contra bundles RDi:

```powershell
.\scripts\verify-local.ps1
```

`verify-local.ps1` también compila y ejecuta `CodexRdiLocalTestRunner`, que valida parser diff, aplicación de hunks, matching de `RemoteEditTarget`, routing multiarchivo y reglas CCSID/formato sin requerir abrir RDi.

## Instalación p2 offline

1. Abrir IBM RDi 9.9.0.2.
2. Ir a `Help > Install New Software...`.
3. Seleccionar `Add... > Archive...`.
4. Elegir:

```text
D:\PLUGIN-CODEX-RDI\com.chriskirsch.codex.rdi.repository\target\com.chriskirsch.codex.rdi.repository-0.2.0-SNAPSHOT.zip
```

5. Instalar `Codex para IBM RDi`.
6. Reiniciar RDi.
7. Abrir `Window > Show View > Other... > Codex > Codex`.

## Prueba MVP endurecida

1. Verificar que `codex --version` devuelva `codex-cli 0.125.0` o superior.
2. Abrir un fuente RPGLE/CL/COBOL/DDS remoto en RDi.
3. Abrir la vista `Codex` y confirmar `app-server conectado`.
4. Probar envío con `Enter` y salto con `Shift+Enter`.
5. Pulsar `Agregar editor` y confirmar chip de contexto.
6. Preguntar: `podrías decirme qué archivos hay en la biblioteca QGPL?`.
7. Preguntar: `lista los miembros del archivo fuente QDDSSRC en la biblioteca CEHP1`.
8. Preguntar: `lee CEHP1/QDDSSRC(TESTING.PF) y resume su contenido`.
9. En modo `Agent`, pedir un cambio pequeño que devuelva patch.
10. Seleccionar un miembro fuente en Remote Systems y pulsar `Selección RSE`.
11. Confirmar que aparece un chip `LIB/SRCFILE(MEMBER) [IBM i leído]`.
12. En modo `Agent`, pedir un cambio pequeño para el miembro seleccionado.
13. Revisar `Diff Review`:
    - `Target patch`;
    - `Aceptar target`;
    - `Aplicar por archivo` si hay más de un archivo;
    - `Aceptar hunk` con cursor dentro de `@@`;
    - `Rechazar hunk`;
    - `Rechazar todo`.
14. Confirmar que si el editor cambió desde el turno, se bloquea por conflicto de `baseHash`.
15. Pedir un patch para un miembro leído por `lee LIB/SRCFILE(MBR)` y confirmar que `Diff Review` muestra el target registrado.
16. Aplicar el patch y confirmar que se abre/localiza el editor LPEX correcto, queda dirty y no se guarda automáticamente.
17. Probar un diff multiarchivo con dos miembros adjuntos y confirmar que `Diff Review` muestra el reporte `Routing`.
18. Confirmar que `Aplicar por archivo` enruta cada slice cuando todos están resueltos.
19. Probar un diff ambiguo, por ejemplo dos targets con el mismo miembro pero sin biblioteca explícita en la ruta, y confirmar que el plugin bloquea la aplicación.
20. Probar que tabs o líneas excesivas en RPG/DDS/COBOL se bloquean por validación CCSID/formato.
21. Probar `Revert último`.
22. Exportar diagnóstico desde la pestaña `Diagnóstico`.

## Criterios de aceptación

- La vista arranca sin errores.
- El chat aparece como cards y no como transcript plano.
- `codex app-server` aparece conectado y con health summary.
- La selección/editor activo se adjunta como contexto.
- Las consultas QGPL/QDDSSRC usan APIs RDi/RSE, no cache local.
- El diff se puede revisar antes de aplicar.
- Los hunks se pueden aceptar/rechazar individualmente.
- El hash base evita aplicar cambios sobre buffers modificados.
- El editor remoto correcto queda dirty y el guardado a IBM i no ocurre sin aprobación explícita.
- El diagnóstico muestra target remoto, encoding/CCSID y hash base.
- El diagnóstico muestra targets patch registrados.
- El diagnóstico muestra el último reporte de routing multiarchivo.
- La selección RSE/QSYS puede adjuntar contenido de miembros sin depender solo de cache local.
