// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * v1.6.2: builds the downloadable diagnostic bundle as a ZIP.
 *
 * Pure Java (no Android dependencies) so it can be unit tested on the host. Entries always have the same
 * order and timestamps (0), making the output deterministic for the same inputs:
 *   report.txt            human-readable device / app / page-state / log summary
 *   page-diagnostic.json  page state snapshot (counts and error text, never transcript text or audio)
 *   tinyasr.log           full raw application log
 *   events.jsonl          v1.6.4 structured phase/event log (one JSON object per line; may be empty)
 */
final class DiagnosticPack {
    private DiagnosticPack() { }

    static byte[] buildZip(String report, String pageJson, String log, String eventsJsonl) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            put(zos, "report.txt", report == null ? "" : report);
            put(zos, "page-diagnostic.json", pageJson == null || pageJson.trim().isEmpty() ? "{}" : pageJson);
            put(zos, "tinyasr.log", log == null ? "" : log);
            put(zos, "events.jsonl", eventsJsonl == null ? "" : eventsJsonl);
        }
        return bos.toByteArray();
    }

    private static void put(ZipOutputStream zos, String name, String text) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0L);
        zos.putNextEntry(entry);
        zos.write(text.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
