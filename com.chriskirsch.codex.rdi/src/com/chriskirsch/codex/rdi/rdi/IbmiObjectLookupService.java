package com.chriskirsch.codex.rdi.rdi;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.core.runtime.NullProgressMonitor;

import com.ibm.etools.iseries.subsystems.qsys.IQSYSRemoteTypes;
import com.ibm.etools.iseries.subsystems.qsys.api.IBMiConnection;

/**
 * Consulta IBM i usando las conexiones RDi/RSE ya abiertas.
 *
 * Esta clase evita leer la cache del workspace Windows: usa APIs QSYS/RSE de
 * RDi (`IBMiConnection`) para bibliotecas, objetos, miembros y lectura puntual
 * de miembros fuente mediante mirrors temporales de RDi.
 */
public class IbmiObjectLookupService {
    private static final int MAX_ROWS_IN_CONTEXT = 250;
    private static final int MAX_SOURCE_CHARS = 60000;

    private static final Pattern LIBRARY_PATTERN = Pattern.compile(
            "(?iu)\\b(?:biblioteca|librer[ií]a|library|lib)\\s+([A-Z0-9_$#@]{1,10})\\b");
    private static final Pattern IN_LIBRARY_PATTERN = Pattern.compile(
            "(?iu)\\b(?:en|de|dentro\\s+de)\\s+([A-Z0-9_$#@]{1,10})\\b");
    private static final Pattern IBM_I_PATH_PATTERN = Pattern.compile(
            "(?iu)\\b([A-Z0-9_$#@]{1,10})\\s*/\\s*([A-Z0-9_$#@]{1,10})\\s*\\(\\s*([A-Z0-9_$#@.]{1,20})\\s*\\)");
    private static final Pattern MEMBER_PATTERN = Pattern.compile(
            "(?iu)\\b(?:miembro|member)\\s+([A-Z0-9_$#@.]{1,20})\\b");
    private static final Pattern SOURCE_FILE_PATTERN = Pattern.compile(
            "(?iu)\\b(?:archivo\\s+fuente|archivo|fuente|source\\s+physical\\s+file|source\\s+file|spf|file)\\s+([A-Z0-9_$#@]{1,10})\\b");

    private final IbmiSourceMemberService sourceMemberService = new IbmiSourceMemberService();

    /**
     * Lee explícitamente un miembro remoto seleccionado en RSE Navigator.
     *
     * A diferencia del intent parser, aquí el target ya viene resuelto desde la UI
     * de RDi; se usa para que "Agregar selección RSE" adjunte contenido real y no
     * solo metadata/cache visual.
     */
    public LookupResult readTarget(RemoteEditTarget target) {
        if (target == null || !target.isComplete()) {
            return LookupResult.warning("El recurso RSE seleccionado no contiene biblioteca/source file/miembro suficientes para leerlo.");
        }
        List<IBMiConnection> connections = orderedConnections(firstNonBlank(target.connectionHint, target.host));
        if (connections.isEmpty()) {
            return LookupResult.warning("No hay conexiones IBM i disponibles desde RDi/RSE para leer " + target.displayName() + ".");
        }
        List<String> errors = new ArrayList<>();
        SearchIntent intent = new SearchIntent(IntentKind.READ_MEMBER, target.library, target.sourceFile, target.member,
                target.member, null, null, false);
        for (IBMiConnection connection : connections) {
            try {
                if (!connection.isConnected()) {
                    errors.add(describe(connection) + ": conexión no activa");
                    continue;
                }
                IbmiSourceMemberService.SourceMemberContent content =
                        sourceMemberService.readMember(connection, target.library, target.sourceFile, target.member);
                if (!content.success) throw new IllegalStateException(content.message);
                RemoteEditTarget enriched = content.target == null ? target : content.target;
                return LookupResult.context(buildSourceContentContext(connection, intent, content),
                        "IBM i " + describe(connection) + " leído por selección RSE " + target.displayName(), enriched);
            } catch (Exception e) {
                errors.add(describe(connection) + ": " + e.getMessage());
            }
        }
        return LookupResult.warning("No se pudo leer " + target.displayName()
                + " vía RDi/RSE. Intentos: " + String.join("; ", errors));
    }

    public LookupResult resolveIfRequested(String userText, ActiveEditorContext activeEditor) {
        SearchIntent intent = SearchIntent.from(userText);
        if (intent == null) return LookupResult.empty();

        List<IBMiConnection> connections = orderedConnections(activeEditor == null ? null : activeEditor.connection);
        if (connections.isEmpty()) {
            return LookupResult.warning("No hay conexiones IBM i disponibles desde RDi/RSE para consultar " + intent.describeTarget() + ".");
        }

        List<String> errors = new ArrayList<>();
        for (IBMiConnection connection : connections) {
            try {
                if (!connection.isConnected()) {
                    errors.add(describe(connection) + ": conexión no activa");
                    continue;
                }
                switch (intent.kind) {
                    case LIBRARIES:
                        Object[] libraries = connection.listLibraries(intent.libraryPattern, new NullProgressMonitor());
                        return LookupResult.context(buildResourceTableContext(connection, intent, libraries),
                                "IBM i " + describe(connection) + " bibliotecas " + intent.libraryPattern + " (" + safeLength(libraries) + ")");
                    case MEMBERS:
                        Object[] members = connection.listMembers(intent.library, intent.sourceFile, intent.memberPattern, new NullProgressMonitor());
                        return LookupResult.context(buildMemberTableContext(connection, intent, members),
                                "IBM i " + describe(connection) + " " + intent.library + "/" + intent.sourceFile + " (" + safeLength(members) + " miembro(s))");
                    case READ_MEMBER:
                        IbmiSourceMemberService.SourceMemberContent content = sourceMemberService.readMember(connection, intent.library, intent.sourceFile, intent.member);
                        if (!content.success) throw new IllegalStateException(content.message);
                        return LookupResult.context(buildSourceContentContext(connection, intent, content),
                                "IBM i " + describe(connection) + " leído " + intent.library + "/" + intent.sourceFile + "(" + intent.member + ")",
                                content.target);
                    case OPEN_MEMBER:
                        IbmiSourceMemberService.SourceMemberContent opened = sourceMemberService.openMemberInEditor(connection, intent.library, intent.sourceFile, intent.member);
                        if (!opened.success) throw new IllegalStateException(opened.message);
                        return LookupResult.context(buildOpenMemberContext(connection, intent, opened),
                                "IBM i " + describe(connection) + " apertura solicitada " + intent.library + "/" + intent.sourceFile + "(" + intent.member + ")",
                                opened.target);
                    case OBJECTS:
                    default:
                        Object[] objects = listObjects(connection, intent);
                        return LookupResult.context(buildResourceTableContext(connection, intent, objects),
                                "IBM i " + describe(connection) + " " + intent.library + " (" + safeLength(objects) + " objeto(s))");
                }
            } catch (Exception e) {
                errors.add(describe(connection) + ": " + e.getMessage());
            }
        }
        return LookupResult.warning("No se pudo consultar " + intent.describeTarget() + " vía RDi/RSE. Intentos: " + String.join("; ", errors));
    }

    private Object[] listObjects(IBMiConnection connection, SearchIntent intent) throws Exception {
        String[] typeFilter = intent.filesOnly ? new String[] { IQSYSRemoteTypes.TYPE_FILE } : null;
        try {
            return connection.listObjects(intent.library, intent.objectPattern, typeFilter, new NullProgressMonitor());
        } catch (Exception first) {
            return connection.listObjects(intent.library, "*ALL", typeFilter, new NullProgressMonitor());
        }
    }

    private String buildResourceTableContext(IBMiConnection connection, SearchIntent intent, Object[] resources) {
        StringBuilder sb = new StringBuilder();
        sb.append("----- INICIO CONSULTA IBM i EN VIVO DESDE RDi/RSE -----\n");
        sb.append("Origen: APIs RDi/RSE `IBMiConnection`; no es cache local del workspace.\n");
        sb.append("Conexión: ").append(describe(connection)).append('\n');
        sb.append("Consulta: ").append(intent.describeTarget()).append('\n');
        sb.append("Total recibido desde IBM i: ").append(safeLength(resources)).append('\n');
        sb.append("Instrucción para Codex: responde usando esta consulta directa. No digas que falta MCP ni que solo hay cache local.\n\n");
        sb.append("| Nombre | Biblioteca | Tipo | Atributo/Subtipo | Descripción | Tamaño | Modificado |\n");
        sb.append("|---|---|---|---|---|---:|---|\n");
        appendResourceRows(sb, resources);
        sb.append("----- FIN CONSULTA IBM i EN VIVO DESDE RDi/RSE -----\n\n");
        return sb.toString();
    }

    private String buildMemberTableContext(IBMiConnection connection, SearchIntent intent, Object[] members) {
        StringBuilder sb = new StringBuilder();
        sb.append("----- INICIO CONSULTA MIEMBROS IBM i EN VIVO DESDE RDi/RSE -----\n");
        sb.append("Origen: APIs RDi/RSE `IBMiConnection.listMembers`; no es cache local del workspace.\n");
        sb.append("Conexión: ").append(describe(connection)).append('\n');
        sb.append("Source file: ").append(intent.library).append('/').append(intent.sourceFile).append('\n');
        sb.append("Patrón miembro: ").append(intent.memberPattern).append('\n');
        sb.append("Total recibido desde IBM i: ").append(safeLength(members)).append('\n');
        sb.append("Instrucción para Codex: si el usuario pidió listar miembros, responde con esta tabla directa.\n\n");
        sb.append("| Miembro | Biblioteca | Source file | Tipo | Registros | Modificado | Guardado |\n");
        sb.append("|---|---|---|---|---:|---|---|\n");
        if (members != null) {
            int count = 0;
            for (Object member : members) {
                if (count++ >= MAX_ROWS_IN_CONTEXT) break;
                sb.append("| ")
                        .append(escape(invoke(member, "getName"))).append(" | ")
                        .append(escape(invoke(member, "getLibrary"))).append(" | ")
                        .append(escape(parentName(member, intent.sourceFile))).append(" | ")
                        .append(escape(invoke(member, "getSubType"))).append(" | ")
                        .append(safeInt(member, "getNumberOfRecords")).append(" | ")
                        .append(escape(formatDate(invokeObject(member, "getDateModified")))).append(" | ")
                        .append(escape(formatDate(invokeObject(member, "getDateSaved")))).append(" |\n");
            }
            appendTruncation(sb, members.length);
        }
        sb.append("----- FIN CONSULTA MIEMBROS IBM i EN VIVO DESDE RDi/RSE -----\n\n");
        return sb.toString();
    }

    private String buildSourceContentContext(IBMiConnection connection, SearchIntent intent, IbmiSourceMemberService.SourceMemberContent content) {
        String text = content.content == null ? "" : content.content;
        boolean truncated = text.length() > MAX_SOURCE_CHARS;
        if (truncated) text = text.substring(0, MAX_SOURCE_CHARS);
        StringBuilder sb = new StringBuilder();
        sb.append("----- INICIO FUENTE IBM i LEÍDO DESDE RDi/RSE -----\n");
        sb.append("Origen: mirror temporal de RDi creado mediante `ISystemEditableRemoteObject.download`.\n");
        sb.append("Conexión: ").append(describe(connection)).append('\n');
        sb.append("Miembro: ").append(intent.library).append('/').append(intent.sourceFile).append('(').append(intent.member).append(")\n");
        sb.append("Tipo fuente: ").append(nullToEmpty(content.sourceType)).append('\n');
        sb.append("Encoding/CCSID observado: ").append(nullToEmpty(content.encoding)).append('\n');
        sb.append("Mirror local RDi: ").append(nullToEmpty(content.localPath)).append('\n');
        sb.append("Truncado para prompt: ").append(truncated).append("\n\n");
        sb.append("<fuente_ibmi>\n").append(text).append("\n</fuente_ibmi>\n");
        sb.append("----- FIN FUENTE IBM i LEÍDO DESDE RDi/RSE -----\n\n");
        return sb.toString();
    }

    private String buildOpenMemberContext(IBMiConnection connection, SearchIntent intent, IbmiSourceMemberService.SourceMemberContent opened) {
        return "----- APERTURA DE MIEMBRO IBM i SOLICITADA -----\n"
                + "Conexión: " + describe(connection) + "\n"
                + "Miembro: " + intent.library + "/" + intent.sourceFile + "(" + intent.member + ")\n"
                + "Resultado: " + opened.message + "\n"
                + "Instrucción para Codex: informa que RDi/LPEX debería abrir el miembro. Para modificarlo, el usuario debe revisar/aplicar diffs desde el plugin.\n"
                + "----- FIN APERTURA DE MIEMBRO IBM i SOLICITADA -----\n\n";
    }

    private void appendResourceRows(StringBuilder sb, Object[] resources) {
        if (resources != null) {
            int count = 0;
            for (Object resource : resources) {
                if (count++ >= MAX_ROWS_IN_CONTEXT) break;
                sb.append("| ")
                        .append(escape(invoke(resource, "getName"))).append(" | ")
                        .append(escape(invoke(resource, "getLibrary"))).append(" | ")
                        .append(escape(invoke(resource, "getType"))).append(" | ")
                        .append(escape(invoke(resource, "getSubType"))).append(" | ")
                        .append(escape(invoke(resource, "getDescription"))).append(" | ")
                        .append(safeLong(resource, "getSize")).append(" | ")
                        .append(escape(formatDate(invokeObject(resource, "getDateModified")))).append(" |\n");
            }
            appendTruncation(sb, resources.length);
        }
    }

    private void appendTruncation(StringBuilder sb, int length) {
        if (length > MAX_ROWS_IN_CONTEXT) {
            sb.append("| ... | ... | ... | ... | Resultado truncado a ")
                    .append(MAX_ROWS_IN_CONTEXT)
                    .append(" filas para no saturar el prompt | ... | ... |\n");
        }
    }

    private List<IBMiConnection> orderedConnections(String preferredHint) {
        IBMiConnection[] raw = IBMiConnection.getConnections();
        List<IBMiConnection> list = new ArrayList<>();
        if (raw != null) {
            for (IBMiConnection c : raw) {
                if (c != null) list.add(c);
            }
        }
        String hint = preferredHint == null ? "" : preferredHint.toUpperCase(Locale.ROOT);
        list.sort(Comparator.comparing((IBMiConnection c) -> matches(c, hint) ? 0 : 1)
                .thenComparing(this::describe, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private boolean matches(IBMiConnection connection, String hint) {
        if (hint == null || hint.isBlank()) return false;
        return contains(hint, safe(() -> connection.getConnectionName()))
                || contains(hint, safe(() -> connection.getHostName()))
                || contains(hint, safe(() -> connection.getProfileName()));
    }

    private boolean contains(String haystackUpper, String value) {
        return value != null && !value.isBlank() && haystackUpper.contains(value.toUpperCase(Locale.ROOT));
    }

    private String describe(IBMiConnection connection) {
        String name = safe(() -> connection.getConnectionName());
        String host = safe(() -> connection.getHostName());
        String user = safe(() -> connection.getProfileName());
        StringBuilder sb = new StringBuilder();
        if (name != null && !name.isBlank()) sb.append(name);
        if (host != null && !host.isBlank() && !host.equalsIgnoreCase(name)) sb.append(sb.length() == 0 ? "" : " / ").append(host);
        if (user != null && !user.isBlank()) sb.append(" [").append(user).append(']');
        return sb.length() == 0 ? "<IBM i>" : sb.toString();
    }

    private String parentName(Object member, String fallback) {
        Object parent = invokeObject(member, "getParent");
        String name = invoke(parent, "getName");
        return name == null || name.isBlank() ? fallback : name;
    }

    private String invoke(Object target, String method) {
        Object value = invokeObject(target, method);
        return value == null ? "" : String.valueOf(value);
    }

    private Object invokeObject(Object target, String method) {
        if (target == null || method == null) return null;
        try {
            return target.getClass().getMethod(method).invoke(target);
        } catch (Throwable e) {
            return null;
        }
    }

    private String formatDate(Object maybeDate) {
        try {
            if (!(maybeDate instanceof java.util.Date)) return "";
            return new SimpleDateFormat("yyyy-MM-dd HH:mm").format((java.util.Date) maybeDate);
        } catch (Exception e) {
            return "";
        }
    }

    private String escape(String value) {
        if (value == null) return "";
        return value.replace("|", "\\|").replace("\r", " ").replace("\n", " ");
    }

    private long safeLong(Object target, String method) {
        try {
            Object value = invokeObject(target, method);
            return value instanceof Number ? ((Number) value).longValue() : Long.parseLong(String.valueOf(value));
        } catch (Throwable e) {
            return 0L;
        }
    }

    private int safeInt(Object target, String method) {
        try {
            Object value = invokeObject(target, method);
            return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(String.valueOf(value));
        } catch (Throwable e) {
            return 0;
        }
    }

    private int safeLength(Object[] value) {
        return value == null ? 0 : value.length;
    }

    private String safe(ThrowingString supplier) {
        try { return supplier.get(); } catch (Throwable e) { return ""; }
    }

    private String nullToEmpty(String value) { return value == null ? "" : value; }

    private String firstNonBlank(String... values) {
        if (values == null) return "";
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return "";
    }

    private interface ThrowingString { String get() throws Exception; }

    public static final class LookupResult {
        public final boolean requested;
        public final String contextBlock;
        public final String summary;
        public final RemoteEditTarget target;

        private LookupResult(boolean requested, String contextBlock, String summary, RemoteEditTarget target) {
            this.requested = requested;
            this.contextBlock = contextBlock;
            this.summary = summary;
            this.target = target;
        }

        static LookupResult empty() { return new LookupResult(false, "", "", null); }

        static LookupResult context(String contextBlock, String summary) {
            return context(contextBlock, summary, null);
        }

        static LookupResult context(String contextBlock, String summary, RemoteEditTarget target) {
            return new LookupResult(true, contextBlock == null ? "" : contextBlock, summary == null ? "" : summary, target);
        }

        static LookupResult warning(String message) {
            String block = "----- CONSULTA IBM i/RDi NO DISPONIBLE -----\n"
                    + message + "\n"
                    + "Instrucción para Codex: explica esta limitación concreta y no inventes resultados.\n"
                    + "----- FIN CONSULTA IBM i/RDi NO DISPONIBLE -----\n\n";
            return new LookupResult(true, block, message, null);
        }

        public boolean hasContext() { return contextBlock != null && !contextBlock.isBlank(); }
    }

    private enum IntentKind { OBJECTS, MEMBERS, READ_MEMBER, OPEN_MEMBER, LIBRARIES }

    private static final class SearchIntent {
        final IntentKind kind;
        final String library;
        final String sourceFile;
        final String member;
        final String memberPattern;
        final String objectPattern;
        final String libraryPattern;
        final boolean filesOnly;

        private SearchIntent(IntentKind kind, String library, String sourceFile, String member,
                String memberPattern, String objectPattern, String libraryPattern, boolean filesOnly) {
            this.kind = kind;
            this.library = upper(library);
            this.sourceFile = upper(sourceFile);
            this.member = upper(member);
            this.memberPattern = memberPattern == null || memberPattern.isBlank() ? "*" : upper(memberPattern);
            this.objectPattern = objectPattern == null || objectPattern.isBlank() ? "*" : upper(objectPattern);
            this.libraryPattern = libraryPattern == null || libraryPattern.isBlank() ? "*" : upper(libraryPattern);
            this.filesOnly = filesOnly;
        }

        static SearchIntent from(String text) {
            if (text == null || text.isBlank()) return null;
            String normalized = text.toUpperCase(Locale.ROOT);

            PathParts path = parsePath(text);
            if (path != null) {
                if (containsAny(normalized, "ABRE", "ABRIR", "OPEN")) {
                    return new SearchIntent(IntentKind.OPEN_MEMBER, path.library, path.sourceFile, path.member, path.member, null, null, false);
                }
                if (containsAny(normalized, "LEE", "LEER", "MUESTRA", "MOSTRAR", "CONTENIDO", "ANALIZA", "ANALIZAR", "EXPLICA")) {
                    return new SearchIntent(IntentKind.READ_MEMBER, path.library, path.sourceFile, path.member, path.member, null, null, false);
                }
            }

            String sourceFile = findSourceFile(text);
            String member = findMember(text);
            String library = findLibrary(text);
            if (sourceFile != null && member != null && library != null) {
                if (containsAny(normalized, "ABRE", "ABRIR", "OPEN")) {
                    return new SearchIntent(IntentKind.OPEN_MEMBER, library, sourceFile, member, member, null, null, false);
                }
                if (containsAny(normalized, "LEE", "LEER", "MUESTRA", "MOSTRAR", "CONTENIDO", "ANALIZA", "ANALIZAR", "EXPLICA")) {
                    return new SearchIntent(IntentKind.READ_MEMBER, library, sourceFile, member, member, null, null, false);
                }
            }

            if (sourceFile != null && library != null && looksLikeMemberLookup(normalized)) {
                String memberPattern = member == null ? "*" : member;
                return new SearchIntent(IntentKind.MEMBERS, library, sourceFile, null, memberPattern, null, null, false);
            }

            if (looksLikeLibraryList(normalized)) {
                return new SearchIntent(IntentKind.LIBRARIES, null, null, null, null, null, "*", false);
            }

            if (!looksLikeObjectLookup(normalized)) return null;
            if (library == null || library.isBlank()) return null;
            boolean filesOnly = containsAny(normalized, "ARCHIVO", "ARCHIVOS", "FILE", "FILES", "FUENTE", "FUENTES", "SOURCE");
            return new SearchIntent(IntentKind.OBJECTS, library, null, null, null, "*", null, filesOnly);
        }

        String describeTarget() {
            switch (kind) {
                case LIBRARIES: return "bibliotecas patrón " + libraryPattern;
                case MEMBERS: return "miembros " + library + "/" + sourceFile + "(" + memberPattern + ")";
                case READ_MEMBER: return "contenido " + library + "/" + sourceFile + "(" + member + ")";
                case OPEN_MEMBER: return "abrir " + library + "/" + sourceFile + "(" + member + ")";
                case OBJECTS:
                default: return "objetos " + library + " patrón " + objectPattern;
            }
        }

        private static boolean looksLikeObjectLookup(String normalized) {
            return containsAny(normalized, "BIBLIOTECA", "LIBRERIA", "LIBRERÍA", "LIBRARY", " LIB ")
                    && containsAny(normalized, "QUE", "QUÉ", "LISTA", "LISTAR", "HAY", "OBJETO", "OBJETOS", "ARCHIVO", "ARCHIVOS", "FUENTE", "FUENTES", "FILE", "FILES");
        }

        private static boolean looksLikeMemberLookup(String normalized) {
            return containsAny(normalized, "MIEMBRO", "MIEMBROS", "MEMBER", "MEMBERS")
                    && containsAny(normalized, "LISTA", "LISTAR", "HAY", "QUE", "QUÉ", "MUESTRA", "MOSTRAR");
        }

        private static boolean looksLikeLibraryList(String normalized) {
            return containsAny(normalized, "BIBLIOTECAS", "LIBRARIES")
                    && containsAny(normalized, "LISTA", "LISTAR", "HAY", "QUE", "QUÉ", "MUESTRA", "MOSTRAR");
        }

        private static String findLibrary(String text) {
            Matcher direct = LIBRARY_PATTERN.matcher(text);
            if (direct.find()) return direct.group(1);
            Matcher indirect = IN_LIBRARY_PATTERN.matcher(text);
            while (indirect.find()) {
                String candidate = indirect.group(1);
                if (!isStopWord(candidate)) return candidate;
            }
            return null;
        }

        private static String findSourceFile(String text) {
            Matcher matcher = SOURCE_FILE_PATTERN.matcher(text);
            if (matcher.find()) return matcher.group(1);
            return null;
        }

        private static String findMember(String text) {
            Matcher matcher = MEMBER_PATTERN.matcher(text);
            if (matcher.find()) return matcher.group(1);
            return null;
        }

        private static PathParts parsePath(String text) {
            Matcher matcher = IBM_I_PATH_PATTERN.matcher(text);
            if (!matcher.find()) return null;
            return new PathParts(matcher.group(1), matcher.group(2), matcher.group(3));
        }

        private static boolean containsAny(String text, String... needles) {
            for (String needle : needles) {
                if (text.contains(needle)) return true;
            }
            return false;
        }

        private static boolean isStopWord(String value) {
            if (value == null) return true;
            String v = value.toUpperCase(Locale.ROOT);
            return v.equals("LA") || v.equals("EL") || v.equals("LOS") || v.equals("LAS") || v.equals("MI") || v.equals("MIS") || v.equals("ARCHIVO");
        }

        private static String upper(String value) {
            return value == null ? null : value.toUpperCase(Locale.ROOT);
        }
    }

    private static final class PathParts {
        final String library;
        final String sourceFile;
        final String member;
        PathParts(String library, String sourceFile, String member) {
            this.library = library;
            this.sourceFile = sourceFile;
            this.member = member;
        }
    }
}
