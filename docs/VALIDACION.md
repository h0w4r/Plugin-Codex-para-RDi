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

## Instalación p2 offline

1. Abrir IBM RDi 9.9.0.2.
2. Ir a `Help > Install New Software...`.
3. Seleccionar `Add... > Archive...`.
4. Elegir:

```text
D:\PLUGIN-CODEX-RDI\com.chriskirsch.codex.rdi.repository\target\com.chriskirsch.codex.rdi.repository-0.1.8-SNAPSHOT.zip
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
10. Revisar `Diff Review`:
    - `Aceptar todo`;
    - `Aceptar hunk` con cursor dentro de `@@`;
    - `Rechazar hunk`;
    - `Rechazar todo`.
11. Confirmar que si el editor cambió desde el turno, se bloquea por conflicto de `baseHash`.
12. Pedir un patch para un miembro leído por `lee LIB/SRCFILE(MBR)` y confirmar que `Diff Review` muestra `Target: LIB/SRCFILE(MBR)`.
13. Aplicar el patch y confirmar que se abre/localiza el editor LPEX correcto, queda dirty y no se guarda automáticamente.
14. Probar que tabs o líneas excesivas en RPG/DDS/COBOL se bloquean por validación CCSID/formato.
15. Probar `Revert último`.
14. Exportar diagnóstico desde la pestaña `Diagnóstico`.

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
