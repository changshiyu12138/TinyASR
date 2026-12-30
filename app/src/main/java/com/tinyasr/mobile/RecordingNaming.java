// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pure naming/formatting rules for saved recordings (no Android APIs, so it is unit-tested on a
 * plain JVM: {@code tools/java-tests/RecordingNamingTest.java}).
 *
 * File name layout: {@code rec-yyyyMMdd-HHmmss-<lang>-<duration>s.wav}
 *   e.g. {@code rec-20261229-111530-zh-Hans-12s.wav}
 * Sidecar metadata: the same name with {@code .json} instead of {@code .wav}.
 */
final class RecordingNaming {
    static final String PREFIX = "rec-";
    static final String EXT = ".wav";
    static final String META_EXT = ".json";

    private RecordingNaming() { }

    /** @param lang language code such as "zh-Hans" (may be empty/unknown) */
    static String buildFileName(long epochMillis, String lang, int durationSec) {
        String ts = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date(epochMillis));
        String tag = sanitizeLang(lang);
        int dur = Math.max(0, durationSec);
        return PREFIX + ts + (tag.isEmpty() ? "" : "-" + tag) + "-" + dur + "s" + EXT;
    }

    /** Language codes are kept verbatim but reduced to a filename-safe alphabet. */
    static String sanitizeLang(String lang) {
        if (lang == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lang.length() && sb.length() < 16; i++) {
            char c = lang.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) sb.append(c);
            else if (c == '-' || c == '_') sb.append('-');
        }
        return sb.toString();
    }

    /** Sanitises a user-provided display name: no path separators, no control chars, bounded length. */
    static String sanitizeDisplayName(String name) {
        if (name == null) return "";
        StringBuilder sb = new StringBuilder();
        String trimmed = name.trim();
        for (int i = 0; i < trimmed.length() && sb.length() < 80; i++) {
            char c = trimmed.charAt(i);
            if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>'
                    || c == '|' || c < 0x20) {
                continue;
            }
            sb.append(c);
        }
        return sb.toString().trim();
    }

    /** Human readable duration: 0:07, 1:42, 1:02:03. */
    static String formatDuration(int totalSeconds) {
        int s = Math.max(0, totalSeconds);
        int h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    /** Extracts the duration (seconds) from a generated file name; -1 when the name does not match. */
    static int parseDurationSeconds(String fileName) {
        if (fileName == null) return -1;
        int s = fileName.lastIndexOf("-");
        if (s < 0) return -1;
        int e = fileName.indexOf('s', s + 1);
        if (e < 0) return -1;
        try {
            return Integer.parseInt(fileName.substring(s + 1, e));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /** Sidecar metadata path for a recording file name. */
    static String metaName(String wavFileName) {
        if (wavFileName == null) return "";
        if (wavFileName.endsWith(EXT)) return wavFileName.substring(0, wavFileName.length() - EXT.length()) + META_EXT;
        return wavFileName + META_EXT;
    }

    static boolean isRecordingFile(String name) {
        return name != null && name.startsWith(PREFIX) && name.endsWith(EXT);
    }

    /** Bytes -> "1.2 MiB" style label for the list. */
    static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KiB", kb);
        return String.format(Locale.US, "%.1f MiB", kb / 1024.0);
    }
}
