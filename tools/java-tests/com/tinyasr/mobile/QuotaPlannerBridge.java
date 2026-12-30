// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.List;

/**
 * Test-only facade for {@link QuotaPlanner} so desktop JVM tests can build entries and call the policy.
 * Compiled only for tests; never packaged into the APK.
 */
public final class QuotaPlannerBridge {
    private QuotaPlannerBridge() { }

    public static final class Entry {
        public final String name;
        public final long size;
        public final long lastModified;
        public final boolean required;
        public final boolean inUse;

        Entry(QuotaPlanner.Entry e) {
            this.name = e.name;
            this.size = e.size;
            this.lastModified = e.lastModified;
            this.required = e.required;
            this.inUse = e.inUse;
        }
    }

    public static Entry entry(String name, long size, long lastModified, boolean required, boolean inUse) {
        return new Entry(new QuotaPlanner.Entry(name, size, lastModified, required, inUse));
    }

    public static List<String> selectVictims(List<Entry> entries, long quotaBytes, String keep) {
        List<QuotaPlanner.Entry> converted = new ArrayList<>();
        for (Entry e : entries) converted.add(new QuotaPlanner.Entry(e.name, e.size, e.lastModified, e.required, e.inUse));
        return QuotaPlanner.selectVictims(converted, quotaBytes, keep);
    }

    public static long total(List<Entry> entries) {
        List<QuotaPlanner.Entry> converted = new ArrayList<>();
        for (Entry e : entries) converted.add(new QuotaPlanner.Entry(e.name, e.size, e.lastModified, e.required, e.inUse));
        return QuotaPlanner.total(converted);
    }
}
