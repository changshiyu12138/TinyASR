// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v1.6.3: client-side filtering for the diagnostic log viewer.
 *
 * Each log entry starts with a timestamp line {@code MM-dd HH:mm:ss.SSS [LEVEL] [tag] message};
 * continuation lines (stack traces, wrapped messages) belong to the previous entry so a matching
 * header keeps its whole stack trace. Query tokens are ANDed:
 *   plain text        case-insensitive substring of the entry
 *   tag:page-status   exact tag, case-insensitive (tags may contain '-' or '.')
 *   level:error       exact level (DEBUG/INFO/WARN/ERROR), case-insensitive
 *
 * v1.6.8: {@link #index(String)} parses the log once and caches lower-cased entry text, so repeated
 * searches (typing, refresh) do not re-parse or re-lower the whole file for every query. The old
 * {@link #filter(String, String)} entry point is kept as a convenience wrapper.
 */
final class LogFilter {
    /** Default number of log entries rendered per page (v1.8.0). */
    static final int DEFAULT_PAGE_SIZE = 100;

    static final class Result {
        final String text;
        final int matched;
        final int total;

        Result(String text, int matched, int total) {
            this.text = text;
            this.matched = matched;
            this.total = total;
        }
    }

    /** One page of query results; only this page's text is materialised for the UI. */
    static final class Page {
        final String text;
        final int matched;
        final int total;
        final int page;
        final int pages;

        Page(String text, int matched, int total, int page, int pages) {
            this.text = text;
            this.matched = matched;
            this.total = total;
            this.page = page;
            this.pages = pages;
        }
    }

    /** Parsed, immutable log ready for repeated queries. */
    static final class Index {
        private final Entry[] entries;
        private final String allText;

        private Index(List<Entry> list) {
            entries = list.toArray(new Entry[0]);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < entries.length; i++) {
                if (i > 0) sb.append('\n');
                sb.append(entries[i].text);
            }
            allText = sb.toString();
        }

        int size() {
            return entries.length;
        }

        /** Returns one bounded page of entries matching {@code query}. */
        Page page(String query, int requestedPage, int pageSize) {
            return LogFilter.page(this, query, requestedPage, pageSize);
        }
    }

    private static final class Entry {
        final String level;
        final String tag;
        final String text;
        final String lower;

        Entry(String level, String tag, String text) {
            this.level = level;
            this.tag = tag;
            this.text = text;
            this.lower = text.toLowerCase(Locale.ROOT);
        }
    }

    private static final Entry[] NO_ENTRIES = new Entry[0];
    private static final Pattern HEADER = Pattern.compile(
            "^\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3} \\[(DEBUG|INFO|WARN|ERROR)] \\[([^]]+)] ");

    private LogFilter() { }

    private static final class Query {
        final String[] plain;
        final String[] tags;
        final String[] levels;

        Query(String raw) {
            String[] tokens = raw == null ? new String[0] : raw.trim().split("\\s+");
            List<String> p = new ArrayList<>();
            List<String> t = new ArrayList<>();
            List<String> l = new ArrayList<>();
            for (String tokenRaw : tokens) {
                if (tokenRaw.isEmpty()) continue;
                String token = tokenRaw.toLowerCase(Locale.ROOT);
                if (token.startsWith("tag:") && token.length() > 4) {
                    t.add(token.substring(4));
                } else if (token.startsWith("level:") && token.length() > 6) {
                    l.add(token.substring(6));
                } else {
                    p.add(token);
                }
            }
            plain = p.toArray(new String[0]);
            tags = t.toArray(new String[0]);
            levels = l.toArray(new String[0]);
        }

        boolean isEmpty() {
            return plain.length == 0 && tags.length == 0 && levels.length == 0;
        }

        boolean matches(Entry e) {
            if (levels.length > 0) {
                String level = e.level.toLowerCase(Locale.ROOT);
                for (String l : levels) {
                    if (!level.equals(l)) return false;
                }
            }
            if (tags.length > 0) {
                String tag = e.tag.toLowerCase(Locale.ROOT);
                for (String t : tags) {
                    if (!tag.equals(t)) return false;
                }
            }
            for (String p : plain) {
                if (!e.lower.contains(p)) return false;
            }
            return true;
        }
    }

    /** Parse the log once; the returned index can be queried repeatedly from any thread. */
    static Index index(String log) {
        return new Index(parse(log == null ? "" : log));
    }

    static Result filter(String log, String query) {
        return filter(index(log), query);
    }

    static Result filter(Index index, String query) {
        Entry[] entries = index == null ? NO_ENTRIES : index.entries;
        Query q = new Query(query);
        if (q.isEmpty()) {
            String all = index == null ? "" : index.allText;
            return new Result(all, entries.length, entries.length);
        }
        StringBuilder out = new StringBuilder();
        int matched = 0;
        for (Entry e : entries) {
            if (!q.matches(e)) continue;
            if (matched > 0) out.append('\n');
            out.append(e.text);
            matched++;
        }
        return new Result(out.toString(), matched, entries.length);
    }

    /**
     * v1.8.0: paginated filtering. The whole index is scanned (it is already cached), but only the
     * entries of the requested page are turned into display text, so a multi-megabyte log is never
     * loaded into the TextView in one go. An out-of-range page is clamped; {@code matched == 0}
     * yields {@code pages == 0} and an empty page.
     */
    static Page page(Index index, String query, int requestedPage, int pageSize) {
        Entry[] entries = index == null ? NO_ENTRIES : index.entries;
        int perPage = pageSize > 0 ? pageSize : DEFAULT_PAGE_SIZE;
        Query q = new Query(query);
        int[] matched = new int[entries.length];
        int count = 0;
        for (int i = 0; i < entries.length; i++) {
            if (q.isEmpty() || q.matches(entries[i])) matched[count++] = i;
        }
        if (count == 0) return new Page("", 0, entries.length, 0, 0);
        int pages = (count + perPage - 1) / perPage;
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        int from = page * perPage;
        int to = Math.min(count, from + perPage);
        StringBuilder out = new StringBuilder();
        for (int i = from; i < to; i++) {
            if (i > from) out.append('\n');
            out.append(entries[matched[i]].text);
        }
        return new Page(out.toString(), count, entries.length, page, pages);
    }

    private static List<Entry> parse(String log) {
        List<Entry> entries = new ArrayList<>();
        if (log.isEmpty()) return entries;
        String normalized = log.replace("\r\n", "\n").replace('\r', '\n');
        String curLevel = null;
        String curTag = null;
        StringBuilder cur = null;
        int start = 0;
        while (start <= normalized.length()) {
            int nl = normalized.indexOf('\n', start);
            String line = nl < 0 ? normalized.substring(start) : normalized.substring(start, nl);
            Matcher m = HEADER.matcher(line);
            if (m.find()) {
                if (cur != null) entries.add(new Entry(curLevel, curTag, cur.toString()));
                curLevel = m.group(1);
                curTag = m.group(2);
                cur = new StringBuilder(line);
            } else if (cur == null) {
                if (!line.isEmpty()) {
                    curLevel = "";
                    curTag = "";
                    cur = new StringBuilder(line);
                }
            } else {
                cur.append('\n').append(line);
            }
            if (nl < 0) break;
            start = nl + 1;
        }
        if (cur != null) {
            // Drop empty continuation lines introduced by a trailing newline in the file.
            String text = cur.toString();
            while (text.endsWith("\n")) text = text.substring(0, text.length() - 1);
            entries.add(new Entry(curLevel, curTag, text));
        }
        return entries;
    }
}
