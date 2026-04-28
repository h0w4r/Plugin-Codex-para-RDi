package com.chriskirsch.codex.rdi.diff;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.chriskirsch.codex.rdi.rdi.RemoteEditTarget;

/**
 * Planifica cómo aplicar un unified diff multiarchivo contra targets remotos IBM i.
 *
 * La regla de seguridad es intencionalmente conservadora:
 * - si un archivo del diff calza con exactamente un target, se puede aplicar;
 * - si calza con varios, se marca ambiguo y se bloquea;
 * - si no calza con ninguno, se bloquea.
 */
public class PatchRoutingPlanner {
    private final DiffFileSplitter splitter = new DiffFileSplitter();

    /** Construye un plan completo desde texto unified diff. */
    public RoutingPlan plan(String diff, List<RemoteEditTarget> targets) {
        return planSlices(splitter.split(diff), targets);
    }

    /** Construye un plan desde slices ya parseados; útil para pruebas unitarias. */
    public RoutingPlan planSlices(List<DiffFileSlice> slices, List<RemoteEditTarget> targets) {
        List<Route> routes = new ArrayList<>();
        List<RemoteEditTarget> safeTargets = targets == null ? Collections.emptyList() : targets;
        if (slices != null) {
            for (DiffFileSlice slice : slices) {
                routes.add(route(slice, safeTargets));
            }
        }
        return new RoutingPlan(routes);
    }

    private Route route(DiffFileSlice slice, List<RemoteEditTarget> targets) {
        List<RemoteEditTarget> matches = new ArrayList<>();
        for (RemoteEditTarget target : targets) {
            if (target == null || !target.isComplete()) continue;
            if (matches(slice, target)) matches.add(target.copy());
        }
        if (matches.size() == 1) {
            return new Route(slice, RouteStatus.RESOLVED, matches.get(0), matches);
        }
        if (matches.size() > 1) {
            return new Route(slice, RouteStatus.AMBIGUOUS, null, matches);
        }
        return new Route(slice, RouteStatus.UNRESOLVED, null, matches);
    }

    private boolean matches(DiffFileSlice slice, RemoteEditTarget target) {
        if (slice == null || target == null) return false;
        return target.matchesDiffPath(slice.getNewPath())
                || target.matchesDiffPath(slice.getOldPath())
                || target.matchesDiffPath(slice.displayPath());
    }

    /** Estado de ruteo por archivo de diff. */
    public enum RouteStatus {
        RESOLVED,
        AMBIGUOUS,
        UNRESOLVED
    }

    /** Resultado de ruteo para un archivo del diff. */
    public static final class Route {
        private final DiffFileSlice slice;
        private final RouteStatus status;
        private final RemoteEditTarget target;
        private final List<RemoteEditTarget> matches;

        private Route(DiffFileSlice slice, RouteStatus status, RemoteEditTarget target, List<RemoteEditTarget> matches) {
            this.slice = slice;
            this.status = status;
            this.target = target;
            this.matches = Collections.unmodifiableList(new ArrayList<>(matches));
        }

        public DiffFileSlice getSlice() { return slice; }
        public RouteStatus getStatus() { return status; }
        public RemoteEditTarget getTarget() { return target == null ? null : target.copy(); }
        public List<RemoteEditTarget> getMatches() { return matches; }
        public boolean isResolved() { return status == RouteStatus.RESOLVED && target != null; }

        public String displayPath() {
            return slice == null ? "<sin archivo>" : slice.displayPath();
        }

        public String describe() {
            if (isResolved()) {
                return displayPath() + " -> " + target.displayName();
            }
            if (status == RouteStatus.AMBIGUOUS) {
                StringBuilder sb = new StringBuilder(displayPath()).append(" -> ambiguo entre ");
                for (int i = 0; i < matches.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(matches.get(i).displayName());
                }
                return sb.toString();
            }
            return displayPath() + " -> sin target compatible";
        }
    }

    /** Plan completo de ruteo multiarchivo. */
    public static final class RoutingPlan {
        private final List<Route> routes;

        private RoutingPlan(List<Route> routes) {
            this.routes = Collections.unmodifiableList(new ArrayList<>(routes));
        }

        public List<Route> getRoutes() { return routes; }
        public int total() { return routes.size(); }

        public int resolvedCount() {
            int count = 0;
            for (Route route : routes) if (route.isResolved()) count++;
            return count;
        }

        public int ambiguousCount() {
            int count = 0;
            for (Route route : routes) if (route.getStatus() == RouteStatus.AMBIGUOUS) count++;
            return count;
        }

        public int unresolvedCount() {
            int count = 0;
            for (Route route : routes) if (route.getStatus() == RouteStatus.UNRESOLVED) count++;
            return count;
        }

        public boolean hasBlockingIssues() {
            return ambiguousCount() > 0 || unresolvedCount() > 0;
        }

        public String summary() {
            return resolvedCount() + "/" + total() + " resuelto(s), "
                    + ambiguousCount() + " ambiguo(s), "
                    + unresolvedCount() + " sin target";
        }

        public String toDisplayText() {
            StringBuilder sb = new StringBuilder();
            sb.append("Routing: ").append(summary()).append('\n');
            for (Route route : routes) {
                sb.append("  - ").append(route.describe()).append('\n');
            }
            return sb.toString();
        }
    }
}
