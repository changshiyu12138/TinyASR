// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.regex.Pattern;

/**
 * v1.6.5: best-effort redaction for the optional "redacted export" diagnostic bundle.
 *
 * Removes device-identifying report/log fields (manufacturer/model/brand/device/product, build
 * fingerprint, display build, system-property dump and WebView User-Agent), common absolute
 * storage/data paths, content/file URIs and file names with media/document extensions. Pure Java
 * so it can be unit-tested on the host JVM.
 *
 * This is deliberately pattern-based and conservative: the redacted bundle is still useful for
 * diagnosing crashes/downloads, but vendor-specific fields or user-chosen names in unexpected
 * formats may survive, and log detail is reduced. Callers must label the bundle as redacted.
 */
final class DiagnosticRedactor {
    private DiagnosticRedactor() { }

    private static final Pattern REPORT_DEVICE = Pattern.compile("(?m)^Device: .*$");
    private static final Pattern REPORT_FINGERPRINT = Pattern.compile("(?m)^Fingerprint: .*$");
    private static final Pattern REPORT_ANDROID_DISPLAY = Pattern.compile("(?m)^(Android: [^\\r\\n]*?), display=.*$");
    private static final Pattern LOG_ANDROID_DISPLAY = Pattern.compile("(?m)(\\[device\\] Android=[^\\r\\n]*?), display=[^\\r\\n]*");
    private static final Pattern LOG_MANUFACTURER = Pattern.compile("(?m)(\\[device\\] manufacturer=)[^\\r\\n]*");
    private static final Pattern LOG_FINGERPRINT = Pattern.compile("(?m)(\\[device\\] fingerprint=)[^\\r\\n]*");
    private static final Pattern LOG_SYSTEM_PROPS = Pattern.compile("(?m)(\\[device\\] system properties:)[^\\r\\n]*");
    private static final Pattern LOG_USER_AGENT = Pattern.compile("(?m)(\\[webview\\] userAgent=)[^\\r\\n]*");
    private static final Pattern PAGE_USER_AGENT = Pattern.compile("(?m)(\\[page\\] helpers installed; ua=).*?(; secure=)");
    private static final Pattern JSON_UA = Pattern.compile("(?i)(\"ua\"\\s*:\\s*\")[^\"]*(\")");
    private static final Pattern SHARED_COPIED = Pattern.compile("(?m)(shared file copied: ).*?( \\(\\d+ bytes, )");
    private static final Pattern SHARED_HANDED = Pattern.compile("(?m)(handed shared file to page: ).*$");
    private static final Pattern URI = Pattern.compile("(?i)\\b(?:content|file)://[^\\s,;)\\]}]+");
    private static final Pattern ABS_PATH = Pattern.compile("(?<![\\p{L}\\p{N}_:/])/(?:storage|sdcard|data|system|vendor|product|mnt)/[^\\s,;)\\]}]+");
    private static final Pattern REL_PATH = Pattern.compile(
            "(?<![\\p{L}\\p{N}_:/])(?:[\\p{L}\\p{N}_.-]+/)+[\\p{L}\\p{N}_][\\p{L}\\p{N}_.-]*\\.[A-Za-z0-9]{1,8}"
            + "(?![\\p{L}\\p{N}_.])");
    private static final Pattern FILE = Pattern.compile(
            "(?<![\\p{L}\\p{N}_.\\-/])[\\p{L}\\p{N}_][\\p{L}\\p{N}_.-]*\\."
            + "(?:wav|mp3|m4a|aac|ogg|flac|mp4|mkv|mov|webm|srt|vtt|txt|zip|json|dat)"
            + "(?![\\p{L}\\p{N}_.])", Pattern.CASE_INSENSITIVE);

    static String redact(String text) {
        if (text == null || text.isEmpty()) return "";
        String s = text;
        s = REPORT_DEVICE.matcher(s).replaceAll("Device: <redacted>");
        s = REPORT_FINGERPRINT.matcher(s).replaceAll("Fingerprint: <redacted>");
        s = REPORT_ANDROID_DISPLAY.matcher(s).replaceAll("$1");
        s = LOG_ANDROID_DISPLAY.matcher(s).replaceAll("$1");
        s = LOG_MANUFACTURER.matcher(s).replaceAll("$1<redacted>");
        s = LOG_FINGERPRINT.matcher(s).replaceAll("$1<redacted>");
        s = LOG_SYSTEM_PROPS.matcher(s).replaceAll("$1 <redacted>");
        s = LOG_USER_AGENT.matcher(s).replaceAll("$1<redacted>");
        s = PAGE_USER_AGENT.matcher(s).replaceAll("$1<redacted>$2");
        s = JSON_UA.matcher(s).replaceAll("$1<redacted>$2");
        s = SHARED_COPIED.matcher(s).replaceAll("$1<file>$2");
        s = SHARED_HANDED.matcher(s).replaceAll("$1<file>");
        s = URI.matcher(s).replaceAll("<uri>");
        s = ABS_PATH.matcher(s).replaceAll("<path>");
        s = REL_PATH.matcher(s).replaceAll("<path>");
        s = FILE.matcher(s).replaceAll("<file>");
        return s;
    }
}
