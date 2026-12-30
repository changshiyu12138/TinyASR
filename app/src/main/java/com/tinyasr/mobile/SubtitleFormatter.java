// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-JVM formatting for the v1.4.1 timeline: display clocks, copyable timestamped text and
 * SubRip (.srt) / WebVTT (.vtt) subtitle files. No Android dependencies, so it is unit-tested on
 * a plain JVM ({@code tools/java-tests/SubtitleTest.java}).
 *
 * All times are milliseconds relative to the audio the segments belong to.
 */
final class SubtitleFormatter {
    /** Shortest cue used when input has end <= start, so subtitle players accept the cue. */
    static final long MIN_CUE_MS = 300L;

    /** One timed sentence/segment. */
    static final class Segment {
        final long startMs;
        final long endMs;
        final String text;

        Segment(long startMs, long endMs, String text) {
            long s = Math.max(0L, startMs);
            long e = Math.max(s + MIN_CUE_MS, endMs);
            this.startMs = s;
            this.endMs = e;
            this.text = text == null ? "" : text;
        }
    }

    private SubtitleFormatter() { }

    /** "[mm:ss]" or "[h:mm:ss]" (fractions of a second are floored for display). */
    static String clock(long ms) {
        long t = Math.max(0L, ms) / 1000L;
        long h = t / 3600L, m = (t % 3600L) / 60L, s = t % 60L;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    /** End label for a displayed range; a positive-length cue never shows the same label as its start. */
    static String clockEnd(long startMs, long endMs) {
        String end = clock(endMs);
        if (endMs > startMs && end.equals(clock(startMs))) {
            long nextSecond = (Math.max(0L, endMs) / 1000L + 1L) * 1000L;
            end = clock(nextSecond);
        }
        return end;
    }

    /** "HH:MM:SS,mmm" for SubRip. */
    static String srtTime(long ms) {
        long v = Math.max(0L, ms);
        return String.format(Locale.US, "%02d:%02d:%02d,%03d",
                v / 3600000L, (v / 60000L) % 60L, (v / 1000L) % 60L, v % 1000L);
    }

    /** "HH:MM:SS.mmm" for WebVTT. */
    static String vttTime(long ms) {
        long v = Math.max(0L, ms);
        return String.format(Locale.US, "%02d:%02d:%02d.%03d",
                v / 3600000L, (v / 60000L) % 60L, (v / 1000L) % 60L, v % 1000L);
    }

    /** Trims each line, drops blank lines and normalises line endings. */
    static String cleanText(String text) {
        if (text == null) return "";
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(trimmed);
        }
        return sb.toString();
    }

    private static String oneLine(String text) {
        return cleanText(text).replace('\n', ' ').replaceAll("[ \\t]+", " ").trim();
    }

    /** "[mm:ss - mm:ss] text" lines for copying into notes (one line per non-empty segment). */
    static String taggedText(List<Segment> segments) {
        if (segments == null) return "";
        StringBuilder sb = new StringBuilder();
        for (Segment s : segments) {
            if (s == null) continue;
            String t = oneLine(s.text);
            if (t.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append('[').append(clock(s.startMs)).append(" - ").append(clockEnd(s.startMs, s.endMs))
                    .append("] ").append(t);
        }
        return sb.toString();
    }

    /**
     * Flattens several paragraph timelines into one: each paragraph is shifted by the total duration of the
     * previous paragraphs plus {@code gapMs}. Use with {@link #toSrt} / {@link #toVtt} to produce a merged
     * subtitle file for recordings played in sequence.
     */
    static List<Segment> mergeWithOffsets(List<List<Segment>> paragraphs, long gapMs) {
        List<Segment> out = new ArrayList<>();
        if (paragraphs == null) return out;
        long offset = 0L;
        long gap = Math.max(0L, gapMs);
        for (List<Segment> p : paragraphs) {
            if (p == null || p.isEmpty()) continue;
            long end = 0L;
            for (Segment s : p) {
                if (s == null) continue;
                out.add(new Segment(offset + s.startMs, offset + s.endMs, s.text));
                if (s.endMs > end) end = s.endMs;
            }
            offset += end + gap;
        }
        return out;
    }

    /** SubRip file text; empty when there is no cue. Cues are numbered from 1 in list order. */
    static String toSrt(List<Segment> segments) {
        if (segments == null) return "";
        StringBuilder sb = new StringBuilder();
        int cue = 0;
        for (Segment s : segments) {
            if (s == null) continue;
            String t = cleanText(s.text);
            if (t.isEmpty()) continue;
            cue++;
            sb.append(cue).append('\n');
            sb.append(srtTime(s.startMs)).append(" --> ").append(srtTime(s.endMs)).append('\n');
            sb.append(t).append('\n').append('\n');
        }
        return sb.toString();
    }

    /** WebVTT file text (WEBVTT header included); empty when there is no cue. Cue text is escaped. */
    static String toVtt(List<Segment> segments) {
        if (segments == null) return "";
        StringBuilder cues = new StringBuilder();
        int cue = 0;
        for (Segment s : segments) {
            if (s == null) continue;
            String t = cleanText(s.text);
            if (t.isEmpty()) continue;
            cue++;
            cues.append(vttTime(s.startMs)).append(" --> ").append(vttTime(s.endMs)).append('\n');
            cues.append(vttEscape(t)).append('\n').append('\n');
        }
        if (cue == 0) return "";
        return "WEBVTT\n\n" + cues;
    }

    /** WebVTT cue text must escape &amp;, &lt; and &gt;. */
    static String vttEscape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
