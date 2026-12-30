// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.RecordingNamingBridge;

/**
 * Plain-JVM tests for recording file naming/metadata rules.
 * Run with: powershell -File tools/run-java-tests.ps1
 */
public final class RecordingNamingTest {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        testBuildFileNameWithLanguage();
        testBuildFileNameWithoutLanguage();
        testLanguageSanitising();
        testDisplayNameSanitising();
        testDurationFormatting();
        testDurationParsing();
        testMetaName();
        testRecordingFileDetection();
        testSizeFormatting();
        System.out.println();
        System.out.println("RecordingNamingTest: passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }

    private static final long T = 1767000000000L; // fixed epoch for deterministic names

    private static void testBuildFileNameWithLanguage() {
        String n = RecordingNamingBridge.buildFileName(T, "zh-Hans", 12);
        check("name has rec- prefix and .wav", n.startsWith("rec-") && n.endsWith(".wav"));
        check("name embeds language tag and duration", n.contains("-zh-Hans-12s.wav"));
        check("name has no path separators", !n.contains("/") && !n.contains("\\"));
    }

    private static void testBuildFileNameWithoutLanguage() {
        String n = RecordingNamingBridge.buildFileName(T, null, 0);
        check("no language -> no extra tag", n.matches("rec-\\d{8}-\\d{6}-0s\\.wav"));
        check("unknown language ignored", RecordingNamingBridge.buildFileName(T, "", 5).endsWith("-5s.wav"));
    }

    private static void testLanguageSanitising() {
        check("dots removed from language (zh.Hans -> zhHans)", "zhHans".equals(RecordingNamingBridge.sanitizeLang("zh.Hans")));
        check("dashes are kept (zh-Hans)", "zh-Hans".equals(RecordingNamingBridge.sanitizeLang("zh-Hans")));
        check("underscores become dashes", "uz-Latn".equals(RecordingNamingBridge.sanitizeLang("uz_Latn")));
        check("empty language stays empty", RecordingNamingBridge.sanitizeLang(null).isEmpty());
        check("long language truncated to 16", RecordingNamingBridge.sanitizeLang("abcdefghijklmnopqrstuvwxyz").length() <= 16);
    }

    private static void testDisplayNameSanitising() {
        String dirty = "../../etc/passwd";
        String clean = RecordingNamingBridge.sanitizeDisplayName(dirty);
        check("display name drops slashes", !clean.contains("/"));
        check("display name drops backslashes", !RecordingNamingBridge.sanitizeDisplayName("a\\b").contains("\\"));
        check("display name drops control chars", !RecordingNamingBridge.sanitizeDisplayName("a\u0007b").contains("\u0007"));
        check("display name keeps Chinese", "会议记录 2026".equals(RecordingNamingBridge.sanitizeDisplayName("  会议记录 2026  ")));
        check("blank display name -> empty", RecordingNamingBridge.sanitizeDisplayName("   ").isEmpty());
    }

    private static void testDurationFormatting() {
        check("7 s -> 0:07", "0:07".equals(RecordingNamingBridge.formatDuration(7)));
        check("102 s -> 1:42", "1:42".equals(RecordingNamingBridge.formatDuration(102)));
        check("3723 s -> 1:02:03", "1:02:03".equals(RecordingNamingBridge.formatDuration(3723)));
        check("negative -> 0:00", "0:00".equals(RecordingNamingBridge.formatDuration(-5)));
    }

    private static void testDurationParsing() {
        check("parses 12 from generated name", RecordingNamingBridge.parseDurationSeconds("rec-20261229-111530-zh-Hans-12s.wav") == 12);
        check("parses 0", RecordingNamingBridge.parseDurationSeconds("rec-20261229-111530-0s.wav") == 0);
        check("returns -1 for junk", RecordingNamingBridge.parseDurationSeconds("foo.wav") == -1);
    }

    private static void testMetaName() {
        check("wav -> json sidecar (extension replaced)", "rec-a.json".equals(RecordingNamingBridge.metaName("rec-a.wav")));
        check("non-wav appends .json", "x.json".equals(RecordingNamingBridge.metaName("x")));
    }

    private static void testRecordingFileDetection() {
        check("generated name is a recording", RecordingNamingBridge.isRecordingFile("rec-1.wav"));
        check("other wav is not", !RecordingNamingBridge.isRecordingFile("model.wav"));
        check("json sidecar is not a recording", !RecordingNamingBridge.isRecordingFile("rec-1.wav.json"));
    }

    private static void testSizeFormatting() {
        check("512 B", "512 B".equals(RecordingNamingBridge.formatSize(512)));
        check("2 KiB", "2 KiB".equals(RecordingNamingBridge.formatSize(2048)));
        check("1.5 MiB", "1.5 MiB".equals(RecordingNamingBridge.formatSize((long) (1.5 * 1024 * 1024))));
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
