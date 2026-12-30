// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

public final class DownloadProgressBridge {
    private DownloadProgressBridge() { }

    public static long etaSeconds(long got, long total, long prevGot, long prevMillis, long nowMillis) {
        return DownloadProgress.etaSeconds(got, total, prevGot, prevMillis, nowMillis);
    }

    public static String clock(long seconds) {
        return DownloadProgress.clock(seconds);
    }

    public static String etaLabel(long seconds) {
        return DownloadProgress.etaLabel(seconds);
    }
}
