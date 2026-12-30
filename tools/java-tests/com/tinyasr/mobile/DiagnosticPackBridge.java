// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

public final class DiagnosticPackBridge {
    private DiagnosticPackBridge() { }

    public static byte[] buildZip(String report, String pageJson, String log, String eventsJsonl) throws Exception {
        return DiagnosticPack.buildZip(report, pageJson, log, eventsJsonl);
    }

    public static String redact(String text) {
        return DiagnosticRedactor.redact(text);
    }
}
