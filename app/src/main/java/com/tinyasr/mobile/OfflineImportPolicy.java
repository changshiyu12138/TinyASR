// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * v1.6.9: pure-Java rules for importing offline model files into the private cache.
 *
 * The app already validates every network-downloaded model against
 * {@code assets/model-manifest.json} (size + SHA-256). Imported files must satisfy the
 * same rules; this class holds the name/archive-path and capacity decisions that can be
 * tested on a plain JVM without Android. Stream hashing, zip I/O and SAF access live in
 * {@link OfflineModelImporter}.
 */
final class OfflineImportPolicy {
    private OfflineImportPolicy() { }

    static final int ENTRY_IGNORE = 0;
    static final int ENTRY_MODEL = 1;
    static final int ENTRY_INVALID = 2;

    static final String ERROR_PATH = "path";
    static final String ERROR_UNKNOWN = "unknown";

    /** One archive entry classification. {@code folder} is empty for root-level entries. */
    static final class ArchiveEntry {
        final int kind;
        final String name;
        final String folder;
        final String error;

        private ArchiveEntry(int kind, String name, String folder, String error) {
            this.kind = kind;
            this.name = name;
            this.folder = folder;
            this.error = error;
        }
    }

    private static ArchiveEntry ignore() {
        return new ArchiveEntry(ENTRY_IGNORE, "", "", "");
    }

    private static ArchiveEntry invalid(String error) {
        return new ArchiveEntry(ENTRY_INVALID, "", "", error);
    }

    /**
     * Classify one ZIP entry name. Directory entries and common OS metadata are ignored;
     * an allowed model at the root or under one top-level folder is accepted; anything
     * with a traversal/absolute/multi-level path is rejected as "path"; any other regular
     * file is rejected as "unknown".
     */
    static ArchiveEntry classifyArchiveEntry(String rawName, Set<String> allowed) {
        if (rawName == null || allowed == null) return invalid(ERROR_PATH);
        String name = rawName.replace('\\', '/');
        while (name.startsWith("./")) name = name.substring(2);
        if (name.isEmpty()) return invalid(ERROR_PATH);
        if (name.endsWith("/")) return ignore();
        if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")) return invalid(ERROR_PATH);
        String[] parts = name.split("/", -1);
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) return invalid(ERROR_PATH);
        }
        String base = parts[parts.length - 1];
        if ("__MACOSX".equals(parts[0]) || "__MACOSX".equals(base)
                || ".DS_Store".equals(base) || "Thumbs.db".equals(base) || "desktop.ini".equals(base)) {
            return ignore();
        }
        if (parts.length > 2) return invalid(ERROR_PATH);
        if (!allowed.contains(base)) return invalid(ERROR_UNKNOWN);
        String folder = parts.length == 2 ? parts[0] : "";
        return new ArchiveEntry(ENTRY_MODEL, base, folder, "");
    }

    /** True when an archive's model entries are all at the root or all in one top-level folder. */
    static boolean hasConsistentFolderLayout(List<ArchiveEntry> entries) {
        boolean root = false;
        String folder = null;
        for (ArchiveEntry e : entries) {
            if (e == null || e.kind != ENTRY_MODEL) continue;
            if (e.folder == null || e.folder.isEmpty()) {
                root = true;
                continue;
            }
            if (folder == null) folder = e.folder;
            else if (!folder.equals(e.folder)) return false;
        }
        return !(root && folder != null);
    }

    /** True when a raw file's display name is an exact allow-listed model name (no path parts). */
    static boolean isAllowedFileName(String rawName, Set<String> allowed) {
        if (rawName == null || allowed == null) return false;
        for (int i = 0; i < rawName.length(); i++) {
            char c = rawName.charAt(i);
            if (c == '/' || c == '\\' || c == 0) return false;
        }
        return allowed.contains(rawName);
    }

    /** Return model entries (in input order) excluding ignored entries. */
    static List<ArchiveEntry> modelEntries(List<ArchiveEntry> entries) {
        List<ArchiveEntry> out = new ArrayList<>();
        for (ArchiveEntry e : entries) {
            if (e != null && e.kind == ENTRY_MODEL) out.add(e);
        }
        return out;
    }

    /** Duplicate model names within one ZIP (each occurrence after the first). */
    static List<String> duplicateNames(List<ArchiveEntry> entries) {
        List<String> seen = new ArrayList<>();
        List<String> duplicates = new ArrayList<>();
        for (ArchiveEntry e : entries) {
            if (e == null || e.kind != ENTRY_MODEL) continue;
            if (seen.contains(e.name)) duplicates.add(e.name);
            else seen.add(e.name);
        }
        return duplicates;
    }

    /** Bytes that still need a temporary/final file written (valid cached files are skipped). */
    static long bytesToWrite(Map<String, Long> incomingSizes, Set<String> alreadyCached) {
        long total = 0;
        if (incomingSizes == null) return 0;
        for (Map.Entry<String, Long> e : incomingSizes.entrySet()) {
            if (alreadyCached != null && alreadyCached.contains(e.getKey())) continue;
            Long size = e.getValue();
            if (size != null && size > 0) total += size;
        }
        return total;
    }

    static long projectedCacheBytes(long currentCachedBytes, Map<String, Long> incomingSizes,
                                    Set<String> alreadyCached) {
        long current = Math.max(0, currentCachedBytes);
        return current + bytesToWrite(incomingSizes, alreadyCached);
    }

    /** Free-space rule shared with network downloads: incoming bytes plus a 16 MiB safety margin. */
    static boolean fitsFreeSpace(long freeBytes, long bytesToWrite, long marginBytes) {
        return bytesToWrite >= 0 && freeBytes >= bytesToWrite + Math.max(0, marginBytes);
    }

    /** 0 = unlimited; otherwise projected cache bytes must fit the configured quota. */
    static boolean fitsQuota(long projectedBytes, int quotaMb) {
        if (quotaMb <= 0) return true;
        return projectedBytes <= quotaMb * 1024L * 1024L;
    }
}
