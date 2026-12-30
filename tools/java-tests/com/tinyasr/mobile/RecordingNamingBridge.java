// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

/**
 * Test-only facade for {@link RecordingNaming} (package-private), compiled for desktop JVM tests only.
 */
public final class RecordingNamingBridge {
    private RecordingNamingBridge() { }

    public static String buildFileName(long epochMillis, String lang, int durationSec) {
        return RecordingNaming.buildFileName(epochMillis, lang, durationSec);
    }

    public static String sanitizeLang(String lang) {
        return RecordingNaming.sanitizeLang(lang);
    }

    public static String sanitizeDisplayName(String name) {
        return RecordingNaming.sanitizeDisplayName(name);
    }

    public static String formatDuration(int totalSeconds) {
        return RecordingNaming.formatDuration(totalSeconds);
    }

    public static int parseDurationSeconds(String fileName) {
        return RecordingNaming.parseDurationSeconds(fileName);
    }

    public static String metaName(String wavFileName) {
        return RecordingNaming.metaName(wavFileName);
    }

    public static boolean isRecordingFile(String name) {
        return RecordingNaming.isRecordingFile(name);
    }

    public static String formatSize(long bytes) {
        return RecordingNaming.formatSize(bytes);
    }
}
