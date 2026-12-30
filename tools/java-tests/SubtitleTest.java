// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.SubtitleBridge;
import com.tinyasr.mobile.SubtitleBridge.Segment;

import java.util.Arrays;
import java.util.List;

/**
 * Plain-JVM tests for the timeline/subtitle formatting (v1.4.1).
 * Run with: powershell -File tools/run-java-tests.ps1
 */
public final class SubtitleTest {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        testClock();
        testTimestamps();
        testNormalization();
        testTaggedText();
        testSrt();
        testVtt();
        testMergeWithOffsets();
        System.out.println();
        System.out.println("SubtitleTest: passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }

    private static Segment seg(long startMs, long endMs, String text) {
        return SubtitleBridge.seg(startMs, endMs, text);
    }

    private static void testClock() {
        check("clock 0 -> 00:00", "00:00".equals(SubtitleBridge.clock(0)));
        check("clock 59.999s -> 00:59", "00:59".equals(SubtitleBridge.clock(59999)));
        check("clock 60s -> 01:00", "01:00".equals(SubtitleBridge.clock(60000)));
        check("clock 61.5s floors to 01:01", "01:01".equals(SubtitleBridge.clock(61500)));
        check("clock negative -> 00:00", "00:00".equals(SubtitleBridge.clock(-500)));
        check("clock 1h02m03s -> 1:02:03", "1:02:03".equals(SubtitleBridge.clock(3723000)));
        check("clockEnd short cue -> 00:01", "00:01".equals(SubtitleBridge.clockEnd(160, 520)));
        check("clockEnd normal -> 00:03", "00:03".equals(SubtitleBridge.clockEnd(1280, 3880)));
    }

    private static void testTimestamps() {
        check("srtTime 0", "00:00:00,000".equals(SubtitleBridge.srtTime(0)));
        check("srtTime 61.5s", "00:01:01,500".equals(SubtitleBridge.srtTime(61500)));
        check("srtTime 1h02m03.004s", "01:02:03,004".equals(SubtitleBridge.srtTime(3723004)));
        check("srtTime negative clamps to 0", "00:00:00,000".equals(SubtitleBridge.srtTime(-5)));
        check("vttTime uses dot", "01:02:03.004".equals(SubtitleBridge.vttTime(3723004)));
        check("vttTime 61.5s", "00:01:01.500".equals(SubtitleBridge.vttTime(61500)));
    }

    private static void testNormalization() {
        Segment a = seg(1000, 900, "x");
        check("end <= start raised to start + 300ms", a.endMs == 1300);
        Segment b = seg(-50, 500, "x");
        check("negative start clamped to 0", b.startMs == 0 && b.endMs == 500);
        Segment c = seg(100, 200, null);
        check("null text becomes empty", "".equals(c.text));
    }

    private static void testTaggedText() {
        List<Segment> segs = Arrays.asList(seg(160, 520, "Hello!"), seg(1280, 3880, "This is a test."));
        check("taggedText two lines with start/end",
                "[00:00 - 00:01] Hello!\n[00:01 - 00:03] This is a test.".equals(SubtitleBridge.taggedText(segs)));
        check("taggedText collapses newlines and spaces",
                "[00:05 - 00:07] a b".equals(SubtitleBridge.taggedText(Arrays.asList(seg(5000, 7000, "a\n  b")))));
        check("taggedText skips empty text",
                "[00:00 - 00:01] only".equals(SubtitleBridge.taggedText(Arrays.asList(seg(0, 600, "  "), seg(160, 520, "only")))));
        check("taggedText empty list -> empty string", "".equals(SubtitleBridge.taggedText(Arrays.asList())));
    }

    private static void testSrt() {
        List<Segment> segs = Arrays.asList(seg(160, 520, "Hello!"), seg(61500, 63000, "Second line"));
        String srt = "1\n00:00:00,160 --> 00:00:00,520\nHello!\n\n"
                + "2\n00:01:01,500 --> 00:01:03,000\nSecond line\n\n";
        check("toSrt full structure", srt.equals(SubtitleBridge.toSrt(segs)));
        check("toSrt empty list -> empty", "".equals(SubtitleBridge.toSrt(Arrays.asList())));
        check("toSrt null -> empty", "".equals(SubtitleBridge.toSrt(null)));
        check("toSrt skips empty cues and keeps numbering contiguous",
                "1\n00:00:00,500 --> 00:00:01,500\nB\n\n".equals(SubtitleBridge.toSrt(Arrays.asList(seg(0, 300, ""), seg(500, 1500, "B")))));
        check("toSrt keeps multi-line text without blank lines",
                "1\n00:00:00,500 --> 00:00:02,500\nline one\nline two\n\n".equals(SubtitleBridge.toSrt(Arrays.asList(seg(500, 2500, "line one\n\nline two")))));
        check("toSrt keeps & < > unescaped",
                "1\n00:00:00,500 --> 00:00:02,500\nA & B < C > D\n\n".equals(SubtitleBridge.toSrt(Arrays.asList(seg(500, 2500, "A & B < C > D")))));
    }

    private static void testVtt() {
        List<Segment> segs = Arrays.asList(seg(160, 520, "Hello!"), seg(61500, 63000, "A & B < C > D"));
        String vtt = "WEBVTT\n\n00:00:00.160 --> 00:00:00.520\nHello!\n\n"
                + "00:01:01.500 --> 00:01:03.000\nA &amp; B &lt; C &gt; D\n\n";
        check("toVtt header + cues + escaping", vtt.equals(SubtitleBridge.toVtt(segs)));
        check("toVtt empty list -> empty", "".equals(SubtitleBridge.toVtt(Arrays.asList())));
        check("toVtt all-empty cues -> empty (no header)", "".equals(SubtitleBridge.toVtt(Arrays.asList(seg(0, 500, " ")))));
        check("vttEscape leaves plain text alone", "plain".equals(SubtitleBridge.vttEscape("plain")));
    }

    private static void testMergeWithOffsets() {
        List<Segment> p1 = Arrays.asList(seg(0, 1000, "A1"), seg(1200, 2000, "A2"));
        List<Segment> p2 = Arrays.asList(seg(0, 500, "B1"));
        List<Segment> merged = SubtitleBridge.mergeWithOffsets(Arrays.asList(p1, p2), 500);
        check("mergeWithOffsets keeps cue count", merged.size() == 3);
        check("mergeWithOffsets offsets second paragraph by last end + gap",
                merged.size() == 3 && merged.get(2).startMs == 2500 && merged.get(2).endMs == 3000);
        check("mergeWithOffsets keeps first paragraph unchanged",
                merged.size() == 3 && merged.get(0).startMs == 0 && merged.get(1).startMs == 1200 && merged.get(1).endMs == 2000);
        check("mergeWithOffsets gap 0 offsets by previous end",
                SubtitleBridge.mergeWithOffsets(Arrays.asList(p1, p2), 0).get(2).startMs == 2000);
        List<Segment> emptyBetween = SubtitleBridge.mergeWithOffsets(Arrays.asList(p1, Arrays.asList(), p2), 500);
        check("mergeWithOffsets skips empty paragraphs without shifting", emptyBetween.size() == 3 && emptyBetween.get(2).startMs == 2500);
        check("mergeWithOffsets null -> empty", SubtitleBridge.mergeWithOffsets(null, 500).isEmpty());
        check("mergeWithOffsets single paragraph unchanged",
                SubtitleBridge.mergeWithOffsets(Arrays.asList(p1), 500).get(1).startMs == 1200);
        check("merged SRT uses shifted timestamps",
                SubtitleBridge.toSrt(merged).contains("3\n00:00:02,500 --> 00:00:03,000\nB1\n\n"));
        check("merged VTT uses shifted dot timestamps",
                SubtitleBridge.toVtt(merged).contains("00:00:02.500 --> 00:00:03.000\nB1"));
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
