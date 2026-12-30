// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.Arrays;

/**
 * Streaming mono PCM16 -> 16 kHz float resampler (linear interpolation, state kept across chunks).
 *
 * Extracted from {@link NativeMic} so the arithmetic can be unit-tested on a plain desktop JVM
 * (no Android classes), see {@code tools/java-tests/PcmResamplerTest.java}.
 */
final class PcmResampler {
    static final int TARGET_RATE = 16000;

    private float[] pending = new float[0];
    private double phase;

    void reset() {
        pending = new float[0];
        phase = 0;
    }

    /**
     * Converts {@code n} samples of {@code buf} (recorded at {@code rate} Hz) to 16 kHz.
     * Returns the samples that are ready now; the tail needed for interpolation is kept internally.
     */
    float[] process(short[] buf, int n, int rate) {
        if (rate == TARGET_RATE) {
            float[] out = new float[n];
            for (int i = 0; i < n; i++) out[i] = buf[i] / 32768.0f;
            return out;
        }
        final double step = rate / (double) TARGET_RATE;
        float[] merged = new float[pending.length + n];
        System.arraycopy(pending, 0, merged, 0, pending.length);
        for (int i = 0; i < n; i++) merged[pending.length + i] = buf[i] / 32768.0f;

        int cap = (int) Math.ceil((merged.length + 2) / step) + 2;
        float[] tmp = new float[cap];
        int outN = 0;
        double pos = phase;
        while (pos < merged.length - 1) {
            int i = (int) pos;
            double frac = pos - i;
            tmp[outN++] = (float) (merged[i] + (merged[i + 1] - merged[i]) * frac);
            pos += step;
        }
        int keepFrom = (int) Math.floor(pos);
        if (keepFrom < 0) keepFrom = 0;
        if (keepFrom > merged.length) keepFrom = merged.length;
        pending = Arrays.copyOfRange(merged, keepFrom, merged.length);
        phase = pos - keepFrom;
        return Arrays.copyOf(tmp, outN);
    }

    /** Number of source samples currently held back for interpolation (diagnostics/tests). */
    int pendingSamples() {
        return pending.length;
    }
}
