# Diseño visual 0.1.5 - Interfaz Codex RDi

Fecha: 27/04/2026  
Autor: ChrisKirsch / Codex

## Objetivo

Alinear la vista `Codex` de IBM RDi con el concepto visual entregado: panel lateral oscuro, controles compactos, chips de contexto, chat más legible y acento verde semi oscuro en lugar de morado/magenta.

## Cambios de interfaz

- Cabecera superior con `Codex RDi`, botón `Nuevo hilo`, estado del hilo y estado del `app-server`.
- Fila compacta para `Modelo`, `Esfuerzo` y `Modo`.
- Tarjeta de contexto con chips visuales para editor/RSE y acciones `Agregar editor` / `Limpiar`.
- Transcript con fondo oscuro, tipografía monoespaciada y mensajes diferenciados:
  - sistema en texto tenue;
  - usuario con encabezado verde;
  - Codex con encabezado verde suave.
- Composer inferior con entrada multilínea y botón principal `Enviar`.
- `Diff Review` y `Diagnóstico` conservados, pero con tema oscuro/verde consistente.

## Restricciones técnicas

- SWT/JFace puro para compatibilidad con RDi 9.9.0.2.
- Sin librerías visuales externas.
- Sin cambios en el flujo Codex/RDi, mirrors, app-server ni aplicación de patches.

## Archivos principales

- `D:\PLUGIN-CODEX-RDI\com.chriskirsch.codex.rdi\src\com\chriskirsch\codex\rdi\views\CodexView.java`
