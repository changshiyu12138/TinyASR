// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.List;

/** Test-only facade for {@link SubtitleFormatter} (package-private), compiled for desktop JVM tests only. */
public final class SubtitleBridge {
    private SubtitleBridge() { }

    public static final class Segment {
        public final long startMs;
        public final long endMs;
        public final String text;

        Segment(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    public static Segment seg(long startMs, long endMs, String text) {
        SubtitleFormatter.Segment s = new SubtitleFormatter.Segment(startMs, endMs, text);
        return new Segment(s.startMs, s.endMs, s.text);
    }

    private static List<SubtitleFormatter.Segment> conv(List<Segment> in) {
        if (in == null) return null;
        List<SubtitleFormatter.Segment> out = new ArrayList<>();
        for (Segment s : in) {
            out.add(s == null ? null : new SubtitleFormatter.Segment(s.startMs, s.endMs, s.text));
        }
        return out;
    }

    public static String clock(long ms) { return SubtitleFormatter.clock(ms); }
    public static String clockEnd(long startMs, long endMs) { return SubtitleFormatter.clockEnd(startMs, endMs); }
    public static String srtTime(long ms) { return SubtitleFormatter.srtTime(ms); }
    public static String vttTime(long ms) { return SubtitleFormatter.vttTime(ms); }
    public static String taggedText(List<Segment> segments) { return SubtitleFormatter.taggedText(conv(segments)); }
    public static List<Segment> mergeWithOffsets(List<List<Segment>> paragraphs, long gapMs) {
        List<List<SubtitleFormatter.Segment>> convParas = null;
        if (paragraphs != null) {
            convParas = new ArrayList<>();
            for (List<Segment> p : paragraphs) convParas.add(conv(p));
        }
        List<SubtitleFormatter.Segment> merged = SubtitleFormatter.mergeWithOffsets(convParas, gapMs);
        List<Segment> out = new ArrayList<>();
        for (SubtitleFormatter.Segment s : merged) out.add(new Segment(s.startMs, s.endMs, s.text));
        return out;
    }
    public static String toSrt(List<Segment> segments) { return SubtitleFormatter.toSrt(conv(segments)); }
    public static String toVtt(List<Segment> segments) { return SubtitleFormatter.toVtt(conv(segments)); }
    public static String vttEscape(String text) { return SubtitleFormatter.vttEscape(text); }
}
