// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

public final class LogFilterBridge {
    private LogFilterBridge() { }

    public static String[] filter(String log, String query) {
        LogFilter.Result r = LogFilter.filter(log, query);
        return new String[]{r.text, String.valueOf(r.matched), String.valueOf(r.total)};
    }

    /** v1.6.8: build the reusable index once, then run one query against it. */
    public static String[] filterIndexed(String log, String query) {
        return pack(LogFilter.filter(LogFilter.index(log), query));
    }

    /** v1.6.8: run two consecutive queries against the same indexed log and return the second result. */
    public static String[] filterIndexedReuse(String log, String firstQuery, String secondQuery) {
        LogFilter.Index index = LogFilter.index(log);
        LogFilter.filter(index, firstQuery);
        return pack(LogFilter.filter(index, secondQuery));
    }

    /** v1.8.0: one bounded page from a reusable index. */
    public static String[] pageIndexedReuse(String log, String firstQuery, String query, int page, int pageSize) {
        LogFilter.Index index = LogFilter.index(log);
        LogFilter.filter(index, firstQuery);
        return pack(index.page(query, page, pageSize));
    }

    private static String[] pack(LogFilter.Result r) {
        return new String[]{r.text, String.valueOf(r.matched), String.valueOf(r.total)};
    }

    private static String[] pack(LogFilter.Page p) {
        return new String[]{p.text, String.valueOf(p.matched), String.valueOf(p.total),
                String.valueOf(p.page), String.valueOf(p.pages)};
    }
}
