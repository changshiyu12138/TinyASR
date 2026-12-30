// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.QuotaPlannerBridge;

import java.util.Arrays;
import java.util.List;

/**
 * Plain-JVM tests for the cache quota / LRU eviction policy.
 * Run with: powershell -File tools/run-java-tests.ps1
 */
public final class QuotaPlannerTest {
    private static int passed = 0;
    private static int failed = 0;
    private static final long MB = 1024L * 1024L;

    public static void main(String[] args) {
        testUnlimitedEvictsNothing();
        testWithinQuotaEvictsNothing();
        testEvictsOldestFirst();
        testNeverEvictsRequiredComponents();
        testNeverEvictsJustWrittenFile();
        testNeverEvictsInUseDownload();
        testStopsAsSoonAsItFits();
        testAllCandidatesExhaustedStillOverQuota();
        System.out.println();
        System.out.println("QuotaPlannerTest: passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }

    // sizes in MiB: components 1.85 + 3.70 + 0.68, English pack 31.85, Chinese pack 35.52
    private static List<QuotaPlannerBridge.Entry> realistic(long englishMtime, long chineseMtime) {
        return Arrays.asList(
                QuotaPlannerBridge.entry("silero_vad.onnx.gz", (long) (1.85 * MB), 1_000L, true, false),
                QuotaPlannerBridge.entry("tinylid.bin.gz", (long) (3.70 * MB), 1_000L, true, false),
                QuotaPlannerBridge.entry("tinypar.tpar.gz", (long) (0.68 * MB), 1_000L, true, false),
                QuotaPlannerBridge.entry("en-ru-uk.tzf.gz", (long) (31.85 * MB), englishMtime, false, false),
                QuotaPlannerBridge.entry("zh.tzf.gz", (long) (35.52 * MB), chineseMtime, false, false)
        );
    }

    private static void testUnlimitedEvictsNothing() {
        List<String> v = QuotaPlannerBridge.selectVictims(realistic(10, 20), 0, "zh.tzf.gz");
        check("quota 0 (unlimited) evicts nothing", v.isEmpty());
    }

    private static void testWithinQuotaEvictsNothing() {
        List<String> v = QuotaPlannerBridge.selectVictims(realistic(10, 20), 300 * MB, "zh.tzf.gz");
        check("total 73.6 MiB under a 300 MiB quota evicts nothing", v.isEmpty());
    }

    private static void testEvictsOldestFirst() {
        List<String> v = QuotaPlannerBridge.selectVictims(realistic(10, 20), 60 * MB, "zh.tzf.gz");
        check("73.6 MiB over a 60 MiB quota evicts exactly the English pack (oldest)", v.equals(Arrays.asList("en-ru-uk.tzf.gz")));
    }

    private static void testNeverEvictsRequiredComponents() {
        List<String> v = QuotaPlannerBridge.selectVictims(realistic(10, 20), 10 * MB, "zh.tzf.gz");
        check("required components are never evicted", !v.contains("silero_vad.onnx.gz")
                && !v.contains("tinylid.bin.gz") && !v.contains("tinypar.tpar.gz"));
    }

    private static void testNeverEvictsJustWrittenFile() {
        List<String> v = QuotaPlannerBridge.selectVictims(realistic(100, 5), 40 * MB, "zh.tzf.gz");
        check("the just-written file is kept even if it is the oldest", !v.contains("zh.tzf.gz"));
    }

    private static void testNeverEvictsInUseDownload() {
        List<QuotaPlannerBridge.Entry> e = Arrays.asList(
                QuotaPlannerBridge.entry("silero_vad.onnx.gz", 2 * MB, 1L, true, false),
                QuotaPlannerBridge.entry("en-ru-uk.tzf.gz", 32 * MB, 5L, false, true),   // downloading
                QuotaPlannerBridge.entry("zh.tzf.gz", 36 * MB, 9L, false, false)
        );
        List<String> v = QuotaPlannerBridge.selectVictims(e, 40 * MB, null);
        check("a file being downloaded is never evicted", !v.contains("en-ru-uk.tzf.gz") && v.contains("zh.tzf.gz"));
    }

    private static void testStopsAsSoonAsItFits() {
        List<QuotaPlannerBridge.Entry> e = Arrays.asList(
                QuotaPlannerBridge.entry("a.tzf.gz", 30 * MB, 1L, false, false),
                QuotaPlannerBridge.entry("b.tzf.gz", 30 * MB, 2L, false, false),
                QuotaPlannerBridge.entry("c.tzf.gz", 30 * MB, 3L, false, false)
        );
        List<String> v = QuotaPlannerBridge.selectVictims(e, 65 * MB, null);
        check("evicts only until the total fits (90 -> 60 <= 65)", v.equals(Arrays.asList("a.tzf.gz")));
    }

    private static void testAllCandidatesExhaustedStillOverQuota() {
        List<QuotaPlannerBridge.Entry> e = Arrays.asList(
                QuotaPlannerBridge.entry("silero_vad.onnx.gz", 2 * MB, 1L, true, false),
                QuotaPlannerBridge.entry("tinypar.tpar.gz", 1 * MB, 1L, true, false)
        );
        List<String> v = QuotaPlannerBridge.selectVictims(e, 1 * MB, null);
        check("only required files left: nothing to evict, no crash", v.isEmpty());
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
