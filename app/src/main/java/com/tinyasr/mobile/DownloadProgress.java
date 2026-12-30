// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.Locale;

/**
 * v1.8.1: small pure-Java helpers for the download manager ETA display. ETA is derived from the
 * progress observed between two UI refreshes; insufficient or non-linear samples return -1 so the
 * UI simply omits an estimate instead of showing a misleading value.
 */
final class DownloadProgress {
    private static final long MIN_SAMPLE_MS = 400L;

    private DownloadProgress() { }

    /**
     * @return remaining seconds (at least 1), 0 when already complete, or -1 when no reliable
     *         estimate can be derived yet.
     */
    static long etaSeconds(long got, long total, long prevGot, long prevMillis, long nowMillis) {
        if (total <= 0L || got >= total) return 0L;
        if (got < 0L || prevGot < 0L || prevMillis < 0L || nowMillis < 0L) return -1L;
        long deltaGot = got - prevGot;
        long deltaMs = nowMillis - prevMillis;
        if (deltaGot <= 0L || deltaMs < MIN_SAMPLE_MS) return -1L;
        double bytesPerSec = deltaGot * 1000.0 / deltaMs;
        if (bytesPerSec <= 0.0 || Double.isNaN(bytesPerSec) || Double.isInfinite(bytesPerSec)) return -1L;
        long seconds = (long) Math.ceil((total - got) / bytesPerSec);
        return Math.max(1L, seconds);
    }

    /** Formats seconds as m:ss or h:mm:ss; negative input returns an empty string. */
    static String clock(long seconds) {
        if (seconds < 0L) return "";
        long s = seconds;
        long h = s / 3600L;
        long m = (s % 3600L) / 60L;
        long sec = s % 60L;
        if (h > 0L) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    /** ETA text shown after the localized "ETA " label; zero/unknown values are omitted. */
    static String etaLabel(long seconds) {
        if (seconds <= 0L) return "";
        return clock(seconds);
    }
}
