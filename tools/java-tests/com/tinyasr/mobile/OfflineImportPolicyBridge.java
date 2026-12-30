// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** v1.6.9: plain-JVM bridge for OfflineImportPolicy (no Android classes). */
public final class OfflineImportPolicyBridge {
    private OfflineImportPolicyBridge() { }

    private static Set<String> setOf(String[] names) {
        Set<String> s = new HashSet<>();
        if (names != null) for (String n : names) if (n != null) s.add(n);
        return s;
    }

    /** Returns {kind, name, folder, error}. */
    public static String[] classify(String rawName, String[] allowed) {
        OfflineImportPolicy.ArchiveEntry e = OfflineImportPolicy.classifyArchiveEntry(rawName, setOf(allowed));
        return new String[]{String.valueOf(e.kind), e.name, e.folder, e.error};
    }

    public static boolean layoutOk(String[] rawNames, String[] allowed) {
        Set<String> a = setOf(allowed);
        List<OfflineImportPolicy.ArchiveEntry> entries = new ArrayList<>();
        for (String n : rawNames) entries.add(OfflineImportPolicy.classifyArchiveEntry(n, a));
        return OfflineImportPolicy.hasConsistentFolderLayout(entries);
    }

    public static String duplicates(String[] rawNames, String[] allowed) {
        Set<String> a = setOf(allowed);
        List<OfflineImportPolicy.ArchiveEntry> entries = new ArrayList<>();
        for (String n : rawNames) entries.add(OfflineImportPolicy.classifyArchiveEntry(n, a));
        return String.join(",", OfflineImportPolicy.duplicateNames(entries));
    }

    public static boolean isAllowedFileName(String rawName, String[] allowed) {
        return OfflineImportPolicy.isAllowedFileName(rawName, setOf(allowed));
    }

    /** sizes: "name=bytes" entries. */
    public static long bytesToWrite(String[] sizes, String[] cached) {
        return OfflineImportPolicy.bytesToWrite(parseSizes(sizes), setOf(cached));
    }

    public static long projectedCacheBytes(long current, String[] sizes, String[] cached) {
        return OfflineImportPolicy.projectedCacheBytes(current, parseSizes(sizes), setOf(cached));
    }

    public static boolean fitsFreeSpace(long freeBytes, long bytesToWrite, long marginBytes) {
        return OfflineImportPolicy.fitsFreeSpace(freeBytes, bytesToWrite, marginBytes);
    }

    public static boolean fitsQuota(long projectedBytes, int quotaMb) {
        return OfflineImportPolicy.fitsQuota(projectedBytes, quotaMb);
    }

    private static Map<String, Long> parseSizes(String[] sizes) {
        Map<String, Long> m = new LinkedHashMap<>();
        if (sizes != null) {
            for (String s : sizes) {
                int eq = s.indexOf('=');
                if (eq > 0) m.put(s.substring(0, eq), Long.parseLong(s.substring(eq + 1)));
            }
        }
        return m;
    }
}
