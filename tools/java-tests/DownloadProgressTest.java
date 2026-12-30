// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.DownloadProgressBridge;

/** v1.8.1: JVM checks for the download ETA arithmetic and clock formatting. */
public class DownloadProgressTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) passed++; else { failed++; System.out.println("FAIL  " + name); }
    }

    public static void main(String[] args) {
        check("half done at constant speed", DownloadProgressBridge.etaSeconds(50, 100, 30, 0, 1000) == 3);
        check("exact remaining seconds", DownloadProgressBridge.etaSeconds(90, 100, 70, 1000, 2000) == 1);
        check("complete returns zero", DownloadProgressBridge.etaSeconds(100, 100, 90, 0, 1000) == 0);
        check("over-complete returns zero", DownloadProgressBridge.etaSeconds(101, 100, 90, 0, 1000) == 0);
        check("unknown total returns zero", DownloadProgressBridge.etaSeconds(10, 0, 5, 0, 1000) == 0);
        check("no delta returns unknown", DownloadProgressBridge.etaSeconds(50, 100, 50, 0, 1000) == -1);
        check("decreasing sample returns unknown", DownloadProgressBridge.etaSeconds(40, 100, 50, 0, 1000) == -1);
        check("short interval rejected", DownloadProgressBridge.etaSeconds(50, 100, 30, 0, 399) == -1);
        check("minimum interval accepted", DownloadProgressBridge.etaSeconds(50, 100, 30, 0, 400) == 1);
        check("negative previous sample rejected", DownloadProgressBridge.etaSeconds(50, 100, -1, 0, 1000) == -1);
        check("clock zero", DownloadProgressBridge.clock(0).equals("0:00"));
        check("clock minute boundary", DownloadProgressBridge.clock(60).equals("1:00"));
        check("clock hour+ minutes", DownloadProgressBridge.clock(3661).equals("1:01:01"));
        check("clock negative empty", DownloadProgressBridge.clock(-1).equals(""));
        check("eta label omits zero/unknown", DownloadProgressBridge.etaLabel(0).isEmpty()
                && DownloadProgressBridge.etaLabel(-1).isEmpty());
        check("eta label formats positive", DownloadProgressBridge.etaLabel(65).equals("1:05"));
        System.out.println("DownloadProgressTest: passed=" + passed + " failed=" + failed);
        if (failed != 0) System.exit(1);
    }
}
