// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.DiagnosticPackBridge;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** v1.6.2: JVM checks for the downloadable diagnostic ZIP (DiagnosticPack). */
public final class DiagnosticPackTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL  " + name);
        }
    }

    private static Map<String, String> readZip(byte[] zip) throws Exception {
        Map<String, String> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                String name = e.getName();
                byte[] buf = in.readAllBytes();
                check("no duplicate entry " + name, !out.containsKey(name));
                out.put(name, new String(buf, StandardCharsets.UTF_8));
            }
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        String report = "TinyASR Android diagnostic bundle\nApp: 1.6.2 (15)\nDevice: 测试设备\n";
        String page = "{\n  \"schema\": 1,\n  \"recording\": {\"active\": false, \"audioSeconds\": 522},\n  \"engine\": {\"lastError\": \"RuntimeError: unreachable\"}\n}";
        String log = "12-29 16:00:00.000 [ERROR] [engine] ENGINE FAILURE\n";
        String events = "{\"ts\":1798515000000,\"kind\":\"phase\",\"tag\":\"page\",\"fields\":{\"phase\":\"first_text\",\"ms\":350}}\n";
        byte[] zip = DiagnosticPackBridge.buildZip(report, page, log, events);
        check("non-empty zip", zip != null && zip.length > 100);

        List<String> names = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) names.add(e.getName());
        }
        check("four entries", names.size() == 4);
        check("entry order report/page/log/events", names.size() == 4
                && "report.txt".equals(names.get(0))
                && "page-diagnostic.json".equals(names.get(1))
                && "tinyasr.log".equals(names.get(2))
                && "events.jsonl".equals(names.get(3)));

        Map<String, String> entries = readZip(zip);
        check("report round-trips UTF-8", report.equals(entries.get("report.txt")));
        check("page JSON round-trips", page.equals(entries.get("page-diagnostic.json")));
        check("log round-trips", log.equals(entries.get("tinyasr.log")));
        check("events JSONL round-trips", events.equals(entries.get("events.jsonl")));
        check("events JSONL keeps fields", entries.get("events.jsonl").contains("\"phase\":\"first_text\""));
        check("events JSONL keeps latency", entries.get("events.jsonl").contains("\"ms\":350"));
        check("page snapshot keeps engine error", entries.get("page-diagnostic.json").contains("RuntimeError: unreachable"));
        check("no transcript text in snapshot", !entries.get("page-diagnostic.json").contains("转写正文"));

        byte[] zip2 = DiagnosticPackBridge.buildZip(report, page, log, events);
        check("deterministic output for same input", java.util.Arrays.equals(zip, zip2));

        byte[] empty = DiagnosticPackBridge.buildZip(null, null, null, null);
        Map<String, String> e2 = readZip(empty);
        check("null report becomes empty", "".equals(e2.get("report.txt")));
        check("null page snapshot becomes {}", "{}".equals(e2.get("page-diagnostic.json")));
        check("null log becomes empty", "".equals(e2.get("tinyasr.log")));
        check("null events becomes empty", "".equals(e2.get("events.jsonl")));
        byte[] blank = DiagnosticPackBridge.buildZip("r", "   ", "l", "  ");
        Map<String, String> e3 = readZip(blank);
        check("blank page snapshot becomes {}", "{}".equals(e3.get("page-diagnostic.json")));

        String big = "日志".repeat(5000);
        byte[] bigZip = DiagnosticPackBridge.buildZip(big, "{}", big, big);
        check("large UTF-8 bundle is compressed", bigZip.length < big.getBytes(StandardCharsets.UTF_8).length);

        // v1.6.5: optional redacted export (DiagnosticRedactor).
        check("redact null becomes empty", "".equals(DiagnosticPackBridge.redact(null)));
        check("redact empty stays empty", "".equals(DiagnosticPackBridge.redact("")));
        String rawLog = ""
                + "12-29 20:00:00.000 [INFO] [device] manufacturer=Google, brand=google, model=Pixel 8, device=shiba, product=shiba\n"
                + "12-29 20:00:00.001 [INFO] [device] Android=15 (API 35), display=AP3A.240905.015, characteristics=unknown\n"
                + "12-29 20:00:00.002 [INFO] [device] fingerprint=google/shiba/shiba:15/AP3A.240905.015\n"
                + "12-29 20:00:00.003 [INFO] [device] system properties: ro.product.model=Pixel 8; ro.build.host=secret-host; \n"
                + "12-29 20:00:00.004 [INFO] [webview] provider=com.google.android.webview, version=124.0\n"
                + "12-29 20:00:00.005 [INFO] [webview] userAgent=Mozilla/5.0 (Linux; Android 15; Pixel 8)\n"
                + "12-29 20:00:00.005 [INFO] [page] helpers installed; ua=Mozilla/5.0 (Linux; Android 15; Pixel 8); secure=true; isolated=false; cores=8\n"
                + "12-29 20:00:00.006 [INFO] [share] shared file copied: My Secret Recording.wav (123 bytes, audio/wav)\n"
                + "12-29 20:00:00.007 [INFO] [share] handed shared file to page: My Secret Notes.txt\n"
                + "12-29 20:00:00.008 [INFO] [share] ACTION_SEND received: candidates=[content://com.example/secret/voice.wav], type=audio/wav\n"
                + "12-29 20:00:00.009 [INFO] [rec] player opened; file=rec-20261229-123456-en-23s.wav, segments=4\n"
                + "12-29 20:00:00.010 [INFO] [rec] recording saved: rec-20261229-123456-en-23s.wav (123 bytes)\n"
                + "12-29 20:00:00.011 [INFO] [rec] export path=/storage/emulated/0/Download/TinyASR/private-notes.zip\n"
                + "12-29 20:00:00.012 [INFO] [model] model cached and verified: en-ru-uk.tzf.gz (33400935 bytes, sha256 5215…)\n"
                + "12-29 20:00:00.013 [INFO] [app] TinyASR Android version=1.6.5 (18), package=com.tinyasr.mobile\n"
                + "12-29 20:00:00.014 [INFO] [diag] Diagnostic bundle exported to Download/TinyASR/tinyasr-diagnostics-20261230-175052.zip\n"
                + "12-29 20:00:00.015 [INFO] [diag] shared cache/diagnostics/tinyasr-diagnostics-share-20261230-175053.zip\n";
        String red = DiagnosticPackBridge.redact(rawLog);
        check("redact device log line", red.contains("[device] manufacturer=<redacted>"));
        check("redact Android keeps release/API", red.contains("[device] Android=15 (API 35)"));
        check("redact fingerprint line", red.contains("[device] fingerprint=<redacted>"));
        check("redact system properties", red.contains("[device] system properties: <redacted>"));
        check("redact user agent log", red.contains("[webview] userAgent=<redacted>"));
        check("redact page helper user agent", red.contains("[page] helpers installed; ua=<redacted>; secure=true; isolated=false; cores=8"));
        check("redact shared filename with spaces", red.contains("shared file copied: <file> (123 bytes, audio/wav)"));
        check("redact handed shared filename", red.contains("handed shared file to page: <file>"));
        check("redact content URI", red.contains("candidates=[<uri>], type=audio/wav"));
        check("redact recording file names", red.contains("player opened; file=<file>, segments=4")
                && red.contains("recording saved: <file> (123 bytes)"));
        check("redact absolute path", red.contains("export path=<path>"));
        check("redact relative export and share paths", red.contains("Diagnostic bundle exported to <path>")
                && red.contains("shared <path>") && !red.contains("Download/TinyASR")
                && !red.contains("tinyasr-diagnostics-"));
        check("redact keeps model cache diagnostics", red.contains("model cached and verified: en-ru-uk.tzf.gz"));
        check("redact keeps app/package lines", red.contains("TinyASR Android version=1.6.5 (18), package=com.tinyasr.mobile"));
        check("redact removes identifiers and user names", !red.contains("Pixel 8") && !red.contains("shiba")
                && !red.contains("AP3A") && !red.contains("secret-host") && !red.contains("Mozilla")
                && !red.contains("Secret Recording") && !red.contains("Secret Notes")
                && !red.contains("content://") && !red.contains("/storage/emulated"));
        String rawReport = "Device: Google / google / Pixel 8\n"
                + "Android: 15 (API 35), display=AP3A.240905.015\n"
                + "Fingerprint: google/shiba/shiba:15/AP3A.240905.015\n"
                + "WebView: com.google.android.webview 124.0 (124.0)\n";
        String redReport = DiagnosticPackBridge.redact(rawReport);
        check("redact report header fields", redReport.contains("Device: <redacted>")
                && redReport.contains("Android: 15 (API 35)\n")
                && redReport.contains("Fingerprint: <redacted>")
                && !redReport.contains("Pixel 8") && !redReport.contains("AP3A"));
        check("redact report keeps WebView version", redReport.contains("WebView: com.google.android.webview 124.0"));
        String rawPage = "{\"page\":{\"path\":\"/web/index.html\"},\"ua\":\"Mozilla/5.0 (Linux; Android 15; Pixel 8)\",\"transcript\":{\"chars\":12}}";
        String redPage = DiagnosticPackBridge.redact(rawPage);
        check("redact page UA JSON value", redPage.contains("\"ua\":\"<redacted>\"")
                && redPage.contains("\"path\":\"/web/index.html\"")
                && redPage.contains("\"chars\":12") && !redPage.contains("Pixel 8"));
        String unicodeLog = "[rec] file=会议录音.wav\n";
        check("redact unicode filename", "[rec] file=<file>".equals(DiagnosticPackBridge.redact(unicodeLog).trim()));

        System.out.println("DiagnosticPackTest: passed=" + passed + " failed=" + failed);
        if (failed != 0) System.exit(1);
    }
}
