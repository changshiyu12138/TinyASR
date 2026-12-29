package com.tinyasr.mobile;

public final class DiagnosticPackBridge {
    private DiagnosticPackBridge() { }

    public static byte[] buildZip(String report, String pageJson, String log) throws Exception {
        return DiagnosticPack.buildZip(report, pageJson, log);
    }
}
