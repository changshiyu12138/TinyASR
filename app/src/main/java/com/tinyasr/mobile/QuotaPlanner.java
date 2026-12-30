// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure cache-eviction policy used when the model cache exceeds its quota.
 *
 * Extracted from {@link WebAssetServer#enforceQuota} so the selection can be unit-tested
 * (see {@code tools/java-tests/QuotaPlannerTest.java}). Rules:
 *   - never evict the file that was just written ({@code keep});
 *   - never evict required base components (VAD, language ID, paragraph model);
 *   - never evict a file that is currently downloading;
 *   - evict least-recently-modified first until the total fits the quota.
 */
final class QuotaPlanner {
    static final class Entry {
        final String name;
        final long size;
        final long lastModified;
        final boolean required;
        final boolean inUse;
        Entry(String name, long size, long lastModified, boolean required, boolean inUse) {
            this.name = name;
            this.size = size;
            this.lastModified = lastModified;
            this.required = required;
            this.inUse = inUse;
        }
    }

    private QuotaPlanner() { }

    /** Total bytes of all entries. */
    static long total(List<Entry> entries) {
        long sum = 0;
        for (Entry e : entries) sum += e.size;
        return sum;
    }

    /**
     * Chooses the entries to delete so that the remaining total is at most {@code quotaBytes}.
     *
     * @param quotaBytes quota in bytes; {@code <= 0} means unlimited (nothing is evicted)
     * @param keep       name of the file just written (never evicted), may be null
     * @return names to delete, in eviction order (oldest first); empty when already within quota
     */
    static List<String> selectVictims(List<Entry> entries, long quotaBytes, String keep) {
        List<String> victims = new ArrayList<>();
        if (quotaBytes <= 0) return victims;
        long remaining = total(entries);
        if (remaining <= quotaBytes) return victims;

        List<Entry> candidates = new ArrayList<>();
        for (Entry e : entries) {
            if (e.required || e.inUse) continue;
            if (keep != null && keep.equals(e.name)) continue;
            candidates.add(e);
        }
        Collections.sort(candidates, (a, b) -> Long.compare(a.lastModified, b.lastModified));
        for (Entry e : candidates) {
            if (remaining <= quotaBytes) break;
            victims.add(e.name);
            remaining -= e.size;
        }
        return victims;
    }
}
