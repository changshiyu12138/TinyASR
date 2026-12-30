// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Native microphone fallback for environments where WebView's navigator.mediaDevices.getUserMedia()
 * cannot start an audio source (for example HarmonyOS / 卓易通 containers report
 * "Could not start audio source").
 *
 * Captures with android.media.AudioRecord, resamples to 16 kHz mono float PCM and delivers
 * little-endian float32 chunks (Base64) to the page through {@link Sink}. The page's existing
 * recognition pipeline, VAD, language detection and recording UI are reused unchanged.
 */
final class NativeMic {
    interface Sink {
        void chunk(String base64LittleEndianFloat32);
        void error(String message);
    }

    private final Context context;
    private final Sink sink;

    private AudioRecord record;
    private Thread thread;
    private volatile boolean running;
    private int captureRate = 16000;
    private long totalSamples;
    private String lastError = "";

    // streaming linear resampler (used when the device must capture at 44.1/48 kHz)
    private final PcmResampler resampler = new PcmResampler();

    NativeMic(Context context, Sink sink) {
        this.context = context.getApplicationContext();
        this.sink = sink;
    }

    synchronized boolean isRunning() {
        return running && record != null;
    }

    synchronized String lastError() {
        return lastError;
    }

    /** Starts native capture. Returns a string starting with "OK" on success, "ERR: ..." otherwise. */
    synchronized String start() {
        stopLocked(false);
        lastError = "";
        totalSamples = 0;
        resampler.reset();

        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            lastError = "RECORD_AUDIO permission not granted";
            DiagLog.e("mic", "native start failed: " + lastError);
            return "ERR: " + lastError;
        }

        logInputDevices();

        final int[] sources = {
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.DEFAULT,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
        };
        final int[] rates = {16000, 48000, 44100, 32000};
        StringBuilder attempts = new StringBuilder();
        AudioRecord chosen = null;
        int chosenRate = 0;
        int chosenSource = 0;
        int chosenBuf = 0;

        outer:
        for (int source : sources) {
            for (int rate : rates) {
                AudioRecord r = null;
                try {
                    int minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    if (minBuf <= 0) minBuf = rate * 2 / 5;
                    int bufBytes = Math.max(minBuf * 2, rate * 2 / 5);
                    r = new AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufBytes);
                    int state = r.getState();
                    if (state != AudioRecord.STATE_INITIALIZED) {
                        attempts.append(sourceName(source)).append('/').append(rate).append(":state=").append(state).append("; ");
                        r.release();
                        continue;
                    }
                    try {
                        r.startRecording();
                    } catch (Throwable t) {
                        attempts.append(sourceName(source)).append('/').append(rate).append(":start=").append(t.getClass().getSimpleName()).append(':').append(t.getMessage()).append("; ");
                        r.release();
                        continue;
                    }
                    if (r.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                        attempts.append(sourceName(source)).append('/').append(rate).append(":recState=").append(r.getRecordingState()).append("; ");
                        r.release();
                        continue;
                    }
                    chosen = r;
                    chosenRate = rate;
                    chosenSource = source;
                    chosenBuf = bufBytes;
                    break outer;
                } catch (Throwable t) {
                    attempts.append(sourceName(source)).append('/').append(rate).append(':').append(t.getClass().getSimpleName()).append(':').append(t.getMessage()).append("; ");
                    if (r != null) {
                        try { r.release(); } catch (Throwable ignored) { }
                    }
                }
            }
        }

        if (chosen == null) {
            lastError = "AudioRecord init failed (" + attempts.toString().trim() + ")";
            DiagLog.e("mic", "native start failed: " + lastError);
            return "ERR: " + lastError;
        }

        record = chosen;
        captureRate = chosenRate;
        running = true;
        final AudioRecord rec = chosen;
        final int readLen = Math.max(160, chosenRate / 10); // ~100 ms per read
        thread = new Thread(() -> captureLoop(rec, readLen), "tinyasr-native-mic");
        thread.setDaemon(true);
        thread.start();

        String info = "source=" + sourceName(chosenSource) + "(" + chosenSource + ") rate=" + chosenRate
                + " bufferBytes=" + chosenBuf + " readSamples=" + readLen;
        DiagLog.i("mic", "native AudioRecord started: " + info);
        return "OK " + info;
    }

    /** Stops capture and releases AudioRecord. */
    synchronized String stop() {
        return stopLocked(true);
    }

    private String stopLocked(boolean writeLog) {
        boolean hadAnything = (record != null) || running || totalSamples > 0;
        running = false;
        AudioRecord r = record;
        Thread t = thread;
        record = null;
        thread = null;
        if (r != null) {
            if (t != null && t != Thread.currentThread()) {
                // The capture loop uses non-blocking reads, so it should notice running=false within ~10 ms.
                try { t.join(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                if (t.isAlive()) {
                    // Last resort: stop() may unblock a read on quirky devices, then wait a little longer.
                    try { r.stop(); } catch (Throwable ignored) { }
                    try { t.join(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                if (t.isAlive()) {
                    // Never release AudioRecord while the capture thread might still be using it.
                    DiagLog.e("mic", "native capture thread still alive after stop; AudioRecord not released to avoid use-after-release");
                } else {
                    try { r.stop(); } catch (Throwable ignored) { }
                    try { r.release(); } catch (Throwable ignored) { }
                }
            } else {
                try { r.stop(); } catch (Throwable ignored) { }
                try { r.release(); } catch (Throwable ignored) { }
            }
        }
        if (writeLog && hadAnything) {
            DiagLog.i("mic", "native AudioRecord stopped; totalSamples=" + totalSamples
                    + " (" + String.format(java.util.Locale.US, "%.2f", totalSamples / 16000.0) + " s)"
                    + (lastError.isEmpty() ? "" : ", lastError=" + lastError));
        }
        return "OK stopped samples=" + totalSamples;
    }

    private void captureLoop(final AudioRecord rec, int readLen) {
        short[] buf = new short[readLen];
        long chunks = 0;
        int rate = captureRate;
        String fatal = null;
        try {
            while (running) {
                int n = rec.read(buf, 0, buf.length, AudioRecord.READ_NON_BLOCKING);
                if (n == 0) {
                    try { Thread.sleep(10); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    continue;
                }
                if (n < 0) {
                    if (!running) break;
                    fatal = "AudioRecord.read failed: " + n + " (state=" + safeState(rec) + ")";
                    lastError = fatal;
                    DiagLog.e("mic", fatal);
                    break;
                }
                if (n == 0) continue;
                float[] out = resampler.process(buf, n, rate);
                if (out == null || out.length == 0) continue;
                totalSamples += out.length;
                chunks++;
                if (chunks == 1) {
                    DiagLog.i("mic", "native mic first chunk delivered: " + out.length + " samples (capture rate " + rate + ")");
                } else if (chunks % 50 == 0) {
                    DiagLog.i("mic", "native mic streaming: chunks=" + chunks + ", deliveredSeconds="
                            + String.format(java.util.Locale.US, "%.1f", totalSamples / 16000.0) + ", running=" + running);
                }
                sendFloats(out);
            }
        } catch (Throwable t) {
            fatal = "native capture exception: " + t;
            lastError = fatal;
            DiagLog.e("mic", fatal, t);
        } finally {
            running = false;
            if (fatal != null) {
                try { sink.error(fatal); } catch (Throwable ignored) { }
            }
        }
    }

    private int safeState(AudioRecord r) {
        try { return r.getRecordingState(); } catch (Throwable t) { return -999; }
    }

    private void sendFloats(float[] out) {
        ByteBuffer bb = ByteBuffer.allocate(out.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : out) bb.putFloat(v);
        String b64 = Base64.encodeToString(bb.array(), Base64.NO_WRAP);
        try {
            sink.chunk(b64);
        } catch (Throwable t) {
            DiagLog.e("mic", "sink.chunk failed", t);
        }
    }

    private void logInputDevices() {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                DiagLog.w("mic", "AudioManager unavailable");
                return;
            }
            android.media.AudioDeviceInfo[] devices = am.getDevices(AudioManager.GET_DEVICES_INPUTS);
            StringBuilder sb = new StringBuilder("input devices=").append(devices == null ? 0 : devices.length);
            if (devices != null) {
                for (android.media.AudioDeviceInfo d : devices) {
                    sb.append(" [").append(d.getType()).append(":").append(d.getProductName()).append("]");
                }
            }
            DiagLog.i("mic", sb.toString());
        } catch (Throwable t) {
            DiagLog.w("mic", "list input devices failed: " + t);
        }
    }

    private static String sourceName(int source) {
        switch (source) {
            case MediaRecorder.AudioSource.MIC: return "MIC";
            case MediaRecorder.AudioSource.VOICE_RECOGNITION: return "VOICE_RECOGNITION";
            case MediaRecorder.AudioSource.VOICE_COMMUNICATION: return "VOICE_COMMUNICATION";
            case MediaRecorder.AudioSource.DEFAULT: return "DEFAULT";
            default: return "SRC" + source;
        }
    }
}
