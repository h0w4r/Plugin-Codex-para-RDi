package com.chriskirsch.codex.rdi.tests;

import java.util.Arrays;
import java.util.List;

import com.chriskirsch.codex.rdi.diff.DiffFileSlice;
import com.chriskirsch.codex.rdi.diff.DiffFileSplitter;
import com.chriskirsch.codex.rdi.diff.DocumentPatchApplier;
import com.chriskirsch.codex.rdi.diff.PatchApplyResult;
import com.chriskirsch.codex.rdi.diff.PatchRoutingPlanner;
import com.chriskirsch.codex.rdi.rdi.EncodingPolicyValidator;
import com.chriskirsch.codex.rdi.rdi.RemoteEditTarget;

/**
 * Runner de pruebas local sin JUnit.
 *
 * Motivo: el build PDE/Tycho de RDi ya es suficientemente delicado; este runner
 * valida las clases puras del plugin con javac/java normales y se ejecuta desde
 * scripts/verify-local.ps1 antes de empaquetar el update site.
 */
public final class CodexRdiLocalTestRunner {
    private int executed;

    public static void main(String[] args) {
        CodexRdiLocalTestRunner runner = new CodexRdiLocalTestRunner();
        runner.run();
    }

    private void run() {
        testDiffSplitterMultiFile();
        testDocumentPatchApplierPreservesCrlf();
        testRemoteTargetMatching();
        testPatchRoutingPlannerResolvedAmbiguousUnresolved();
        testEncodingPolicyValidatorBlocksFixedFormatRisks();
        System.out.println("Pruebas locales Codex RDi OK: " + executed);
    }

    private void testDiffSplitterMultiFile() {
        String diff = ""
                + "diff --git a/CEHP1/QDDSSRC(TESTING.PF) b/CEHP1/QDDSSRC(TESTING.PF)\n"
                + "--- a/CEHP1/QDDSSRC(TESTING.PF)\n"
                + "+++ b/CEHP1/QDDSSRC(TESTING.PF)\n"
                + "@@ -1 +1 @@\n"
                + "-A\n"
                + "+B\n"
                + "diff --git a/CEHP1/QRPGLESRC(DEMO.RPGLE) b/CEHP1/QRPGLESRC(DEMO.RPGLE)\n"
                + "--- a/CEHP1/QRPGLESRC(DEMO.RPGLE)\n"
                + "+++ b/CEHP1/QRPGLESRC(DEMO.RPGLE)\n"
                + "@@ -2 +2 @@\n"
                + "-C\n"
                + "+D\n";
        List<DiffFileSlice> slices = new DiffFileSplitter().split(diff);
        assertEquals(2, slices.size(), "split multiarchivo");
        assertEquals("CEHP1/QDDSSRC(TESTING.PF)", slices.get(0).displayPath(), "path slice 1");
        assertEquals("CEHP1/QRPGLESRC(DEMO.RPGLE)", slices.get(1).displayPath(), "path slice 2");
        executed++;
    }

    private void testDocumentPatchApplierPreservesCrlf() {
        String original = "A\r\nB\r\nC\r\n";
        String diff = "--- a/TESTING.PF\n+++ b/TESTING.PF\n@@ -1,3 +1,3 @@\n A\n-B\n+B2\n C\n";
        PatchApplyResult result = new DocumentPatchApplier().apply(original, diff);
        assertTrue(result.isSuccess(), "patch simple debe aplicar");
        assertEquals("A\r\nB2\r\nC\r\n", result.getContent(), "CRLF preservado");
        executed++;
    }

    private void testRemoteTargetMatching() {
        RemoteEditTarget target = target("PUB400.COM", "CEHP1", "QDDSSRC", "TESTING.PF");
        assertTrue(target.matchesDiffPath("CEHP1/QDDSSRC(TESTING.PF)"), "path tradicional");
        assertTrue(target.matchesDiffPath("/QSYS.LIB/CEHP1.LIB/QDDSSRC.FILE/TESTING.PF.MBR"), "path QSYS");
        assertTrue(target.matchesDiffPath("remote-mirrors/TESTING.PF"), "mirror por miembro");
        assertTrue(!target.matchesDiffPath("CEHP1/QDDSSRC(OTHER.PF)"), "otro miembro no debe calzar");
        executed++;
    }

    private void testPatchRoutingPlannerResolvedAmbiguousUnresolved() {
        String diff = ""
                + "diff --git a/CEHP1/QDDSSRC(TESTING.PF) b/CEHP1/QDDSSRC(TESTING.PF)\n"
                + "--- a/CEHP1/QDDSSRC(TESTING.PF)\n"
                + "+++ b/CEHP1/QDDSSRC(TESTING.PF)\n"
                + "@@ -1 +1 @@\n-A\n+B\n"
                + "diff --git a/TESTING.PF b/TESTING.PF\n"
                + "--- a/TESTING.PF\n"
                + "+++ b/TESTING.PF\n"
                + "@@ -1 +1 @@\n-X\n+Y\n"
                + "diff --git a/NO_TARGET.PF b/NO_TARGET.PF\n"
                + "--- a/NO_TARGET.PF\n"
                + "+++ b/NO_TARGET.PF\n"
                + "@@ -1 +1 @@\n-N\n+M\n";

        List<RemoteEditTarget> targets = Arrays.asList(
                target("PUB400.COM", "CEHP1", "QDDSSRC", "TESTING.PF"),
                target("PUB400.COM", "CEHP2", "QDDSSRC", "TESTING.PF"));
        PatchRoutingPlanner.RoutingPlan plan = new PatchRoutingPlanner().plan(diff, targets);

        assertEquals(3, plan.total(), "total rutas");
        assertEquals(1, plan.resolvedCount(), "resueltos");
        assertEquals(1, plan.ambiguousCount(), "ambiguos");
        assertEquals(1, plan.unresolvedCount(), "sin target");
        assertTrue(plan.hasBlockingIssues(), "plan con ambiguos/no resueltos bloquea");
        executed++;
    }

    private void testEncodingPolicyValidatorBlocksFixedFormatRisks() {
        EncodingPolicyValidator validator = new EncodingPolicyValidator();
        assertTrue(!validator.validate("A\tB\n", "37", 112, "RPGLE").allowed,
                "tabs deben bloquearse en fixed-format");
        assertTrue(!validator.validate("A😀\n", "37", 112, "DDS").allowed,
                "emoji no representable debe bloquearse en CCSID 37");
        assertTrue(validator.validate("A B\n", "1208", 112, "RPGLE").allowed,
                "UTF-8 simple permitido");
        executed++;
    }

    private RemoteEditTarget target(String host, String library, String sourceFile, String member) {
        RemoteEditTarget target = new RemoteEditTarget();
        target.host = host;
        target.connectionHint = host;
        target.library = library;
        target.sourceFile = sourceFile;
        target.member = member;
        target.sourceType = member.endsWith(".PF") ? "PF" : "RPGLE";
        return target;
    }

    private void assertTrue(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " esperado=[" + expected + "] actual=[" + actual + "]");
        }
    }
}
