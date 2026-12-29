package com.tinyasr.mobile;

import static com.tinyasr.mobile.UiText.t;

import android.content.ContentValues;
import android.content.Context;
import android.Manifest;
import android.app.ActivityManager;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.webkit.WebView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Persistent diagnostic log (app logcat + rotating file in filesDir/logs/tinyasr.log).
 * The in-app "诊断" dialog can view, copy, clear and export it (Downloads/TinyASR on API 29+).
 *
 * v1.1.1: normal log writes are queued to a single daemon writer thread (bounded queue, drop-on-full)
 * so callers on the UI/download/JS-bridge threads never block on disk I/O. Crash logs use logSync().
 * Page-originated logs are rate limited (20 lines/second) to prevent log floods from scripts.
 */
final class DiagLog {
    private static final String TAG = "TinyASR";
    private static final long MAX_BYTES = 1500 * 1024;
    private static final int QUEUE_CAPACITY = 4096;
    private static final int JS_MAX_LINES_PER_SECOND = 20;

    private static final Object FILE_LOCK = new Object();
    private static final Object JS_LOCK = new Object();
    private static final BlockingQueue<String> QUEUE = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private static final AtomicLong DROPPED = new AtomicLong(0);
    private static final SimpleDateFormat TS = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
    private static final SimpleDateFormat FILE_TS = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);

    private static Context appContext;
    private static File logFile;
    private static File oldFile;
    private static volatile boolean writerStarted;

    // page-log rate limiter state
    private static long jsWindowStart;
    private static int jsWindowCount;
    private static int jsWindowDropped;

    private DiagLog() { }

    static synchronized void init(Context context) {
        appContext = context.getApplicationContext();
        File dir = new File(appContext.getFilesDir(), "logs");
        if (!dir.isDirectory()) dir.mkdirs();
        logFile = new File(dir, "tinyasr.log");
        oldFile = new File(dir, "tinyasr.old.log");
        synchronized (FILE_LOCK) {
            try {
                if (logFile.length() > MAX_BYTES) {
                    if (oldFile.exists()) oldFile.delete();
                    logFile.renameTo(oldFile);
                }
            } catch (Throwable ignored) { }
        }
        startWriter();
        log("INFO", "diag", "===== app process start =====");
    }

    private static void startWriter() {
        if (writerStarted) return;
        writerStarted = true;
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    String line = QUEUE.take();
                    writeLineBlocking(line);
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable ignored) { }
            }
        }, "tinyasr-diag-writer");
        t.setDaemon(true);
        t.start();
    }

    static String i(String tag, String msg) {
        log("INFO", tag, msg);
        return msg;
    }

    static String w(String tag, String msg) {
        log("WARN", tag, msg);
        return msg;
    }

    static String e(String tag, String msg) {
        log("ERROR", tag, msg);
        return msg;
    }

    static void e(String tag, String msg, Throwable t) {
        log("ERROR", tag, msg + (t == null ? "" : "\n" + Log.getStackTraceString(t)));
    }

    /** Entry point for page JavaScript: tinyasrAndroid.log(level, tag, message). Rate limited. */
    static void fromJs(String level, String tag, String msg) {
        String lv = normalizeLevel(level);
        if (tag == null || tag.isEmpty()) tag = "js";
        if (tag.length() > 40) tag = tag.substring(0, 40);
        if (msg == null) msg = "";
        if (msg.length() > 3500) msg = msg.substring(0, 3500) + "…";

        long now = SystemClock.elapsedRealtime();
        synchronized (JS_LOCK) {
            if (now - jsWindowStart >= 1000) {
                int dropped = jsWindowDropped;
                jsWindowStart = now;
                jsWindowDropped = 0;
                jsWindowCount = 0;
                if (dropped > 0) {
                    writeLogcat("WARN", "js-log-rate", "dropped " + dropped + " page log lines in previous second");
                }
            }
            if (jsWindowCount >= JS_MAX_LINES_PER_SECOND) {
                jsWindowDropped++;
                return;
            }
            jsWindowCount++;
        }
        log(lv, tag, msg);
    }

    private static String normalizeLevel(String level) {
        String lv = level == null ? "INFO" : level.toUpperCase(Locale.US);
        if (!lv.equals("INFO") && !lv.equals("WARN") && !lv.equals("ERROR") && !lv.equals("DEBUG")) lv = "INFO";
        return lv;
    }

    /** Asynchronous normal log call: logcat now, file via the single writer thread. */
    static void log(String level, String tag, String msg) {
        String lv = normalizeLevel(level);
        if (tag == null) tag = "app";
        if (msg == null) msg = "";
        writeLogcat(lv, tag, msg);
        if (logFile == null) return;
        String ts;
        synchronized (TS) { ts = TS.format(new Date()); }
        String line = ts + " [" + lv + "] [" + tag + "] " + msg + "\n";
        if (!QUEUE.offer(line)) {
            long d = DROPPED.incrementAndGet();
            if ((d & 255L) == 1L) {
                try { Log.w(TAG, "[diag] log queue full; dropped lines=" + d); } catch (Throwable ignored) { }
            }
        }
    }

    /** Synchronous write for crash reporting only (bounded, does not wait for the queue). */
    static void logSync(String level, String tag, String msg, Throwable t) {
        String lv = normalizeLevel(level);
        String text = msg + (t == null ? "" : "\n" + Log.getStackTraceString(t));
        writeLogcat(lv, tag == null ? "crash" : tag, text);
        if (logFile == null) return;
        String ts;
        synchronized (TS) { ts = TS.format(new Date()); }
        writeLineBlocking(ts + " [" + lv + "] [" + (tag == null ? "crash" : tag) + "] " + text + "\n");
    }

    private static void writeLogcat(String lv, String tag, String msg) {
        int prio;
        if (lv.equals("ERROR")) prio = Log.ERROR;
        else if (lv.equals("WARN")) prio = Log.WARN;
        else if (lv.equals("DEBUG")) prio = Log.DEBUG;
        else prio = Log.INFO;
        try {
            Log.println(prio, TAG, "[" + tag + "] " + msg);
        } catch (Throwable ignored) { }
    }

    private static void writeLineBlocking(String line) {
        if (logFile == null) return;
        synchronized (FILE_LOCK) {
            try {
                rotateIfNeededLocked();
                try (FileOutputStream out = new FileOutputStream(logFile, true)) {
                    out.write(line.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) { }
        }
    }

    private static void rotateIfNeededLocked() {
        try {
            if (logFile.length() > MAX_BYTES) {
                if (oldFile.exists()) oldFile.delete();
                logFile.renameTo(oldFile);
            }
        } catch (Throwable ignored) { }
    }

    /** Writes any queued lines synchronously for a short bounded time (used before reading/exporting). */
    private static void flushPending(long maxMillis) {
        long deadline = System.nanoTime() + maxMillis * 1_000_000L;
        String line;
        while ((line = QUEUE.poll()) != null) {
            writeLineBlocking(line);
            if (System.nanoTime() > deadline) break;
        }
    }

    static String readAll() {
        if (logFile == null) return t("(诊断日志尚未初始化)");
        flushPending(800);
        synchronized (FILE_LOCK) {
            try {
                if (!logFile.exists()) return t("(暂无日志)");
                long len = logFile.length();
                long skip = Math.max(0, len - MAX_BYTES);
                try (FileInputStream in = new FileInputStream(logFile)) {
                    long skipped = 0;
                    while (skipped < skip) {
                        long n = in.skip(skip - skipped);
                        if (n <= 0) break;
                        skipped += n;
                    }
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                    String text = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    if (skip > 0) text = t("(仅显示最近日志；更早内容已滚动)\n") + text;
                    return sanitizeForDisplay(text);
                }
            } catch (Throwable t) {
                return t("(读取日志失败: ") + t + ")";
            }
        }
    }

    /** Strips control characters (NUL, etc.) that can break UI accessibility/XML serializers and logs. */
    private static String sanitizeForDisplay(String s) {
        StringBuilder sb = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean bad = c == 0 || c == 0x7f || (c < 0x20 && c != '\n' && c != '\r' && c != '\t');
            if (bad) {
                if (sb == null) {
                    sb = new StringBuilder(s.length());
                    sb.append(s, 0, i);
                }
                sb.append(' ');
            } else if (sb != null) {
                sb.append(c);
            }
        }
        return sb == null ? s : sb.toString();
    }

    static void clear() {
        synchronized (FILE_LOCK) {
            try {
                QUEUE.clear();
                if (logFile != null) {
                    try (FileOutputStream out = new FileOutputStream(logFile, false)) {
                        out.write((formatNow() + t(" [INFO] [diag] 日志已清空\n")).getBytes(StandardCharsets.UTF_8));
                    }
                }
                if (oldFile != null && oldFile.exists()) oldFile.delete();
            } catch (Throwable ignored) { }
        }
        try { Log.println(Log.INFO, TAG, t("[diag] 日志已清空")); } catch (Throwable ignored) { }
    }

    /**
     * Saves the current log as UTF-8 text. On Android 10+ it is written to the shared Downloads/TinyASR
     * folder via MediaStore (no storage permission needed); on older versions or if that fails it falls
     * back to the app-specific external directory or internal files dir.
     *
     * Must be called off the main thread (does file/MediaStore I/O).
     *
     * @return a user-facing message describing where the file was saved (or the error).
     */
    static String export(Context context) {
        String text = readAll();
        String name = "tinyasr-log-" + formatFileNow() + ".txt";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        if (Build.VERSION.SDK_INT >= 29 && context != null) {
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TinyASR");
                Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IOException("MediaStore insert returned null");
                try (OutputStream os = context.getContentResolver().openOutputStream(uri)) {
                    if (os == null) throw new IOException("openOutputStream returned null");
                    os.write(data);
                }
                log("INFO", "diag", t("日志已导出到 下载/TinyASR/") + name);
                return t("日志已保存到：下载/TinyASR/") + name;
            } catch (Throwable t) {
                log("WARN", "diag", "MediaStore export failed: " + t);
            }
        }

        try {
            File dir = context != null ? context.getExternalFilesDir("logs") : null;
            if (dir == null) dir = new File(appContext.getFilesDir(), "logs");
            if (!dir.isDirectory()) dir.mkdirs();
            File f = new File(dir, name);
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(data); }
            log("INFO", "diag", t("日志已导出到 ") + f.getAbsolutePath());
            return t("日志已保存到：") + f.getAbsolutePath();
        } catch (Throwable t) {
            log("ERROR", "diag", "export failed: " + t);
            return t("保存日志失败：") + t;
        }
    }

    /**
     * v1.6.2: builds the human-readable diagnostic report that is bundled with the page snapshot and the raw
     * application log. Device identifiers are included (the user explicitly downloads this to report a problem);
     * transcript text, audio, files, location and contacts are not.
     */
    static String buildDiagnosticReport(Context context, String pageSnapshot, String appState, String log) {
        StringBuilder sb = new StringBuilder(64 * 1024);
        sb.append("TinyASR Android diagnostic bundle\n");
        sb.append("Generated: ").append(formatNow()).append("\n");
        String version = "?";
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            version = pi.versionName + " (" + pi.versionCode + ")";
        } catch (Throwable ignored) { }
        sb.append("App: ").append(version).append(" package=").append(context.getPackageName()).append("\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(" / ").append(Build.BRAND)
                .append(" / ").append(Build.MODEL).append("\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT)
                .append("), display=").append(Build.DISPLAY).append("\n");
        sb.append("Fingerprint: ").append(Build.FINGERPRINT).append("\n");
        try {
            PackageInfo wp = WebView.getCurrentWebViewPackage();
            if (wp != null) {
                sb.append("WebView: ").append(wp.packageName).append(" ").append(wp.versionName)
                        .append(" (").append(wp.versionCode).append(")\n");
            } else {
                sb.append("WebView: provider unknown\n");
            }
        } catch (Throwable t) {
            sb.append("WebView: provider query failed: ").append(t).append("\n");
        }
        sb.append("Locale: ").append(Locale.getDefault().toLanguageTag()).append("\n");
        try {
            boolean mic = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            sb.append("Mic permission: ").append(mic ? "granted" : "denied").append("\n");
        } catch (Throwable ignored) { }
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                sb.append("RAM: total=").append(mi.totalMem / 1048576).append(" MiB, available=")
                        .append(mi.availMem / 1048576).append(" MiB, lowMemory=").append(mi.lowMemory).append("\n");
            }
        } catch (Throwable ignored) { }
        sb.append("App state: ").append(appState == null ? "" : appState).append("\n");
        sb.append("\n===== Page diagnostic (JSON; state/counts/error text only, no transcript text) =====\n");
        sb.append(pageSnapshot == null || pageSnapshot.trim().isEmpty() ? "{}" : pageSnapshot).append("\n");
        sb.append("\n===== Application log =====\n").append(log == null ? "" : log).append("\n");
        return sb.toString();
    }

    /**
     * v1.6.2: downloads a ZIP with report.txt, page-diagnostic.json and tinyasr.log. Same destination rules as
     * {@link #export(Context)}: MediaStore Downloads/TinyASR on Android 10+, app external/internal files otherwise.
     * Must be called off the main thread.
     */
    static String exportDiagnostics(Context context, String pageSnapshot, String appState) {
        String log = readAll();
        byte[] data;
        try {
            String report = buildDiagnosticReport(context, pageSnapshot, appState, log);
            String page = pageSnapshot == null || pageSnapshot.trim().isEmpty() ? "{}" : pageSnapshot;
            data = DiagnosticPack.buildZip(report, page, log);
        } catch (Throwable t) {
            log("ERROR", "diag", "diagnostic pack build failed: " + t);
            return t("生成诊断包失败：") + t;
        }
        String name = "tinyasr-diagnostics-" + formatFileNow() + ".zip";
        if (Build.VERSION.SDK_INT >= 29 && context != null) {
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TinyASR");
                Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IOException("MediaStore insert returned null");
                try (OutputStream os = context.getContentResolver().openOutputStream(uri)) {
                    if (os == null) throw new IOException("openOutputStream returned null");
                    os.write(data);
                }
                log("INFO", "diag", t("诊断包已导出到 下载/TinyASR/") + name);
                return t("诊断包已保存到：下载/TinyASR/") + name;
            } catch (Throwable t) {
                log("WARN", "diag", "MediaStore diagnostic export failed: " + t);
            }
        }
        try {
            File dir = context != null ? context.getExternalFilesDir("logs") : null;
            if (dir == null) dir = new File(appContext.getFilesDir(), "logs");
            if (!dir.isDirectory()) dir.mkdirs();
            File f = new File(dir, name);
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(data); }
            log("INFO", "diag", t("诊断包已导出到 ") + f.getAbsolutePath());
            return t("诊断包已保存到：") + f.getAbsolutePath();
        } catch (Throwable t) {
            log("ERROR", "diag", "diagnostic export failed: " + t);
            return t("保存诊断包失败：") + t;
        }
    }

    private static String formatNow() {
        synchronized (TS) { return TS.format(new Date()); }
    }

    private static String formatFileNow() {
        synchronized (FILE_TS) { return FILE_TS.format(new Date()); }
    }
}
