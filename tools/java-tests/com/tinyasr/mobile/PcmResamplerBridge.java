// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

/**
 * Test-only facade so desktop JVM tests can drive {@link PcmResampler} (package-private) from
 * another package without putting test hooks into the shipped class.
 *
 * Kept in tools/java-tests and compiled only for tests; it is never packaged into the APK.
 */
public final class PcmResamplerBridge {
    private static final PcmResampler INSTANCE = new PcmResampler();

    private PcmResamplerBridge() { }

    public static void reset() {
        INSTANCE.reset();
    }

    public static float[] process(short[] buf, int n, int rate) {
        return INSTANCE.process(buf, n, rate);
    }

    public static int pendingSamples() {
        return INSTANCE.pendingSamples();
    }
}
