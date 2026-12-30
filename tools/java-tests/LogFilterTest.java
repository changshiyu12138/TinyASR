// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.LogFilterBridge;

/** v1.6.3: JVM checks for the diagnostic log search / tag / level filter. */
public final class LogFilterTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) passed++; else { failed++; System.out.println("FAIL  " + name); }
    }

    private static String[] f(String log, String query) {
        return LogFilterBridge.filter(log, query);
    }

    private static final String LOG =
            "12-29 17:00:00.000 [INFO] [app] app started\n" +
            "12-29 17:00:01.000 [ERROR] [engine] ENGINE FAILURE\n" +
            "RuntimeError: unreachable\n" +
            "    at pool::zeros\n" +
            "12-29 17:00:02.000 [WARN] [tag-extra] other warning\n" +
            "12-29 17:00:03.000 [ERROR] [engine] engine failed again\n";

    public static void main(String[] args) {
        String[] r = f(LOG, "");
        check("blank query keeps everything", r[0].contains("app started") && r[0].contains("pool::zeros"));
        check("blank query counts all six? entries", r[2].equals("4"));
        check("blank query matched == total", r[1].equals(r[2]));

        r = f(LOG, "engine");
        check("plain keyword is case-insensitive", r[1].equals("2") && r[0].contains("failed again"));
        check("plain keyword excludes unrelated", !r[0].contains("app started"));

        r = f(LOG, "TAG:ENGINE");
        check("tag filter exact and case-insensitive", r[1].equals("2"));
        r = f(LOG, "tag:tag-extra");
        check("tag filter supports hyphen", r[1].equals("1") && r[0].contains("other warning"));
        r = f(LOG, "tag:tag");
        check("tag filter does not substring-match", r[1].equals("0") && r[0].isEmpty());

        r = f(LOG, "level:error");
        check("level filter selects errors", r[1].equals("2") && !r[0].contains("other warning"));
        r = f(LOG, "level:WARN tag:tag-extra");
        check("multiple tokens are ANDed", r[1].equals("1") && r[0].contains("other warning"));
        r = f(LOG, "level:error tag:app");
        check("contradictory tokens yield empty", r[1].equals("0") && r[0].isEmpty() && r[2].equals("4"));

        r = f(LOG, "pool::zeros");
        check("continuation stack line matches its entry", r[1].equals("1") && r[0].contains("ENGINE FAILURE"));
        check("matched entry keeps full stack trace", r[0].contains("RuntimeError: unreachable") && r[0].contains("at pool::zeros"));
        check("matched entry drops other entries", !r[0].contains("other warning") && !r[0].contains("app started"));

        r = f(LOG, "no-such-token");
        check("no match -> empty text", r[1].equals("0") && r[0].isEmpty() && r[2].equals("4"));

        String crlf = LOG.replace("\n", "\r\n");
        r = f(crlf, "tag:engine");
        check("CRLF log parsed", r[1].equals("2") && r[2].equals("4"));
        check("CRLF not left in output", !r[0].contains("\r"));

        r = f("prefix line without timestamp\n12-29 17:00:00.000 [INFO] [app] ok\n", "prefix");
        check("non-timestamp first line is an entry", r[1].equals("1") && r[0].contains("prefix line"));

        r = f("", "tag:engine");
        check("empty log returns empty counts", r[1].equals("0") && r[2].equals("0") && r[0].isEmpty());
        r = f(null, null);
        check("null inputs are safe", r[1].equals("0") && r[2].equals("0") && r[0].isEmpty());

        r = f("12-29 17:00:00.000 [INFO] [app] ok\n", "tag:missing");
        check("tag filter on untagged/none yields zero", r[1].equals("0") && r[0].isEmpty());

        // v1.6.8: reusable index (parse once) and the real page-status error shape.
        String pageErrors =
                "12-30 08:00:00.000 [ERROR] [page-status] 出错：RuntimeError: unreachable\n" +
                "    at pool::zeros\n" +
                "12-30 08:00:01.000 [ERROR] [page-status] Error: Startup failed\n" +
                "12-30 08:00:02.000 [INFO] [page-status] 准备就绪\n";
        r = LogFilterBridge.filterIndexed(pageErrors, "level:error tag:page-status");
        check("indexed filter finds both page-status errors", r[1].equals("2") && r[2].equals("3")
                && r[0].contains("RuntimeError: unreachable") && r[0].contains("Startup failed")
                && !r[0].contains("准备就绪"));
        r = LogFilterBridge.filterIndexed(pageErrors, "pool::zeros");
        check("indexed filter keeps stack continuation with its entry", r[1].equals("1")
                && r[0].contains("RuntimeError: unreachable") && r[0].contains("at pool::zeros"));
        r = LogFilterBridge.filterIndexed(pageErrors, "");
        check("indexed blank query equals plain filter output", r[1].equals("3") && r[2].equals("3")
                && r[0].equals(f(pageErrors, "")[0]));
        r = LogFilterBridge.filterIndexedReuse(LOG, "tag:engine", "level:warn");
        check("same index can be reused for a second query", r[1].equals("1") && r[2].equals("4")
                && r[0].contains("other warning") && !r[0].contains("ENGINE FAILURE"));
        r = LogFilterBridge.filterIndexedReuse(LOG, "", "tag:tag-extra");
        check("index reuse after a blank query still counts all entries", r[1].equals("1") && r[2].equals("4"));
        r = LogFilterBridge.filterIndexed(LOG, "level:error tag:app");
        check("indexed contradictory tokens keep total", r[1].equals("0") && r[2].equals("4") && r[0].isEmpty());
        r = LogFilterBridge.filterIndexed(crlf, "tag:engine");
        check("indexed filter normalizes CRLF", r[1].equals("2") && r[2].equals("4") && !r[0].contains("\r"));
        r = LogFilterBridge.filterIndexed(null, "x");
        check("indexed filter handles null log", r[1].equals("0") && r[2].equals("0") && r[0].isEmpty());
        r = LogFilterBridge.filterIndexed("", "");
        check("indexed filter handles empty log", r[1].equals("0") && r[2].equals("0") && r[0].isEmpty());
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            big.append("12-30 08:00:00.000 [").append(i % 4 == 0 ? "ERROR" : "INFO")
                    .append("] [page-status] entry i=").append(i).append('\n');
        }
        r = LogFilterBridge.filterIndexedReuse(big.toString(), "entry i=1999", "level:error tag:page-status");
        check("reused index over 2000 entries returns 500 page-status errors",
                r[1].equals("500") && r[2].equals("2000") && r[0].contains("entry i=1996"));

        // v1.8.0: bounded pages from a cached index; only the requested page is materialised.
        StringBuilder paged = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            paged.append("12-30 08:00:00.000 [").append(i % 4 == 0 ? "ERROR" : "INFO")
                    .append("] [page-status] entry i=").append(i).append('\n');
        }
        String[] p = LogFilterBridge.pageIndexedReuse(paged.toString(), "entry i=7", "", 0, 100);
        check("page 1/3 counts all entries", p[1].equals("250") && p[2].equals("250")
                && p[3].equals("0") && p[4].equals("3"));
        check("page 1 renders only entries 0..99", p[0].contains("entry i=0") && p[0].contains("entry i=99")
                && !p[0].contains("entry i=100") && p[0].split("\n").length == 100);
        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "", 1, 100);
        check("page 2 renders entries 100..199", p[3].equals("1") && p[0].contains("entry i=100")
                && p[0].contains("entry i=199") && !p[0].contains("entry i=99") && !p[0].contains("entry i=200"));
        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "", 2, 100);
        check("last page has remaining 50 entries", p[0].contains("entry i=200") && p[0].contains("entry i=249")
                && p[0].split("\n").length == 50);
        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "", 999, 100);
        check("out-of-range page clamps to last page", p[3].equals("2") && p[4].equals("3")
                && p[0].contains("entry i=249"));
        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "", -5, 100);
        check("negative page clamps to first page", p[3].equals("0") && p[0].contains("entry i=0")
                && !p[0].contains("entry i=100"));
        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "", 0, 0);
        check("zero page size uses default 100", p[4].equals("3") && p[0].split("\n").length == 100);

        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "level:error tag:page-status", 16, 30);
        check("filtered paging counts 63 matches in 3 pages", p[1].equals("63") && p[2].equals("250")
                && p[3].equals("2") && p[4].equals("3"));
        check("filtered last page has remaining 3 error entries", p[0].contains("entry i=240")
                && p[0].contains("entry i=248") && !p[0].contains("entry i=236")
                && p[0].split("\n").length == 3);
        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "level:error tag:page-status", 0, 30);
        check("filtered first page starts with first match", p[3].equals("0")
                && p[0].startsWith("12-30 08:00:00.000 [ERROR] [page-status] entry i=0")
                && p[0].contains("entry i=4") && p[0].contains("entry i=116")
                && !p[0].contains("entry i=120"));
        p = LogFilterBridge.pageIndexedReuse(paged.toString(), "", "no-such-entry", 0, 100);
        check("no-match page is empty with zero pages", p[0].isEmpty() && p[1].equals("0")
                && p[2].equals("250") && p[3].equals("0") && p[4].equals("0"));

        p = LogFilterBridge.pageIndexedReuse("12-29 17:00:00.000 [INFO] [app] one\n"
                + "12-29 17:00:01.000 [ERROR] [engine] two\n", "", "", 1, 1);
        check("page size one selects second entry", p[1].equals("2") && p[3].equals("1") && p[4].equals("2")
                && p[0].contains("two") && !p[0].contains("one"));
        p = LogFilterBridge.pageIndexedReuse("", "", "", 0, 100);
        check("empty log page has zero pages", p[0].isEmpty() && p[1].equals("0") && p[2].equals("0")
                && p[3].equals("0") && p[4].equals("0"));

        System.out.println("LogFilterTest: passed=" + passed + " failed=" + failed);
        if (failed != 0) System.exit(1);
    }
}
