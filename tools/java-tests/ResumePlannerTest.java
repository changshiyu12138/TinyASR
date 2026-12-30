// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.ResumePlannerBridge;

/**
 * Plain-JVM tests for the download resume/retry state machine.
 * Run with: powershell -File tools/run-java-tests.ps1
 */
public final class ResumePlannerTest {
    private static int passed = 0;
    private static int failed = 0;
    private static final long SIZE = 33_400_935L; // en-ru-uk.tzf.gz

    public static void main(String[] args) {
        testFullDownloadWhenNoPart();
        testResumeFromPartialPart();
        testResumeRejectedWhenNoEtag();
        testVerifyExistingCompletePart();
        testRangeNotSatisfiableDiscards();
        testResumeLengthMismatchDiscards();
        testFullBodyReplacesPart();
        testFullBodySizeMismatchNextSource();
        testTransientCodesRetry();
        testNonTransientCodesNextSource();
        testCompletePartDetection();
        System.out.println();
        System.out.println("ResumePlannerTest: passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }

    private static void testFullDownloadWhenNoPart() {
        expect("no .part -> DOWNLOAD_FULL", 200, 0, false, SIZE, ResumePlannerBridge.decide(0, false, SIZE, 200, SIZE), "DOWNLOAD_FULL", 0);
    }

    private static void testResumeFromPartialPart() {
        long part = 10_000_000L;
        expect("206 mid-file -> RESUME from part", 206, part, true, SIZE,
                ResumePlannerBridge.decide(part, true, SIZE, 206, SIZE - part), "RESUME", part);
    }

    private static void testResumeRejectedWhenNoEtag() {
        long part = 5_000_000L;
        expect("206 without etag -> DISCARD_AND_RESTART", 206, part, false, SIZE,
                ResumePlannerBridge.decide(part, false, SIZE, 206, SIZE - part), "DISCARD_AND_RESTART", 0);
    }

    private static void testVerifyExistingCompletePart() {
        long part = SIZE;
        expect("complete .part -> VERIFY_EXISTING", 0, part, true, SIZE,
                ResumePlannerBridge.decide(part, true, SIZE, 0, 0), "VERIFY_EXISTING", 0);
    }

    private static void testRangeNotSatisfiableDiscards() {
        long part = 40_000_000L; // larger than the entity (stale from another version)
        expect("416 -> DISCARD_AND_RESTART", 416, part, true, SIZE,
                ResumePlannerBridge.decide(part, true, SIZE, 416, 0), "DISCARD_AND_RESTART", 0);
    }

    private static void testResumeLengthMismatchDiscards() {
        long part = 1_000_000L;
        expect("206 with wrong remaining length -> DISCARD_AND_RESTART", 206, part, true, SIZE,
                ResumePlannerBridge.decide(part, true, SIZE, 206, 5_000_000L), "DISCARD_AND_RESTART", 0);
    }

    private static void testFullBodyReplacesPart() {
        long part = 1_000_000L;
        expect("200 with full body -> DOWNLOAD_FULL", 200, part, true, SIZE,
                ResumePlannerBridge.decide(part, true, SIZE, 200, SIZE), "DOWNLOAD_FULL", 0);
    }

    private static void testFullBodySizeMismatchNextSource() {
        long part = 1_000_000L;
        expect("200 with wrong size -> NEXT_SOURCE", 200, part, true, SIZE,
                ResumePlannerBridge.decide(part, true, SIZE, 200, SIZE - 5), "NEXT_SOURCE", 0);
    }

    private static void testTransientCodesRetry() {
        int[] codes = {429, 500, 502, 503, 504, 408};
        for (int c : codes) {
            expect("HTTP " + c + " -> RETRY_LATER", c, 0, false, SIZE,
                    ResumePlannerBridge.decide(0, false, SIZE, c, 0), "RETRY_LATER", 0);
            if (!ResumePlannerBridge.isTransient(c)) {
                check("isTransient(" + c + ")", false);
            }
        }
        check("isTransient covers " + codes.length + " codes", true);
    }

    private static void testNonTransientCodesNextSource() {
        int[] codes = {403, 404, 401, 410};
        for (int c : codes) {
            expect("HTTP " + c + " -> NEXT_SOURCE", c, 0, false, SIZE,
                    ResumePlannerBridge.decide(0, false, SIZE, c, 0), "NEXT_SOURCE", 0);
            if (ResumePlannerBridge.isTransient(c)) check("isTransient(" + c + ") must be false", false);
        }
        check("non-transient codes are not retried", true);
    }

    private static void testCompletePartDetection() {
        check("canVerifyInsteadOfDownload(complete)", ResumePlannerBridge.canVerifyInsteadOfDownload(SIZE, SIZE));
        check("canVerifyInsteadOfDownload(partial) == false",
                !ResumePlannerBridge.canVerifyInsteadOfDownload(SIZE - 1, SIZE));
        check("canVerifyInsteadOfDownload(empty) == false",
                !ResumePlannerBridge.canVerifyInsteadOfDownload(0, SIZE));
    }

    private static void expect(String name, int code, long part, boolean etag, long size,
                               ResumePlannerBridge.Decision d, String action, long from) {
        boolean ok = d.action.equals(action) && (!action.equals("RESUME") || d.resumeFrom == from);
        check(name + " (got " + d + ")", ok);
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
        }
    }
}
