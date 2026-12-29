import com.tinyasr.mobile.DiagnosticPackBridge;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** v1.6.2: JVM checks for the downloadable diagnostic ZIP (DiagnosticPack). */
public final class DiagnosticPackTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL  " + name);
        }
    }

    private static Map<String, String> readZip(byte[] zip) throws Exception {
        Map<String, String> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                String name = e.getName();
                byte[] buf = in.readAllBytes();
                check("no duplicate entry " + name, !out.containsKey(name));
                out.put(name, new String(buf, StandardCharsets.UTF_8));
            }
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        String report = "TinyASR Android diagnostic bundle\nApp: 1.6.2 (15)\nDevice: 测试设备\n";
        String page = "{\n  \"schema\": 1,\n  \"recording\": {\"active\": false, \"audioSeconds\": 522},\n  \"engine\": {\"lastError\": \"RuntimeError: unreachable\"}\n}";
        String log = "12-29 16:00:00.000 [ERROR] [engine] ENGINE FAILURE\n";
        byte[] zip = DiagnosticPackBridge.buildZip(report, page, log);
        check("non-empty zip", zip != null && zip.length > 100);

        List<String> names = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) names.add(e.getName());
        }
        check("three entries", names.size() == 3);
        check("entry order report/page/log", names.size() == 3
                && "report.txt".equals(names.get(0))
                && "page-diagnostic.json".equals(names.get(1))
                && "tinyasr.log".equals(names.get(2)));

        Map<String, String> entries = readZip(zip);
        check("report round-trips UTF-8", report.equals(entries.get("report.txt")));
        check("page JSON round-trips", page.equals(entries.get("page-diagnostic.json")));
        check("log round-trips", log.equals(entries.get("tinyasr.log")));
        check("page snapshot keeps engine error", entries.get("page-diagnostic.json").contains("RuntimeError: unreachable"));
        check("no transcript text in snapshot", !entries.get("page-diagnostic.json").contains("转写正文"));

        byte[] zip2 = DiagnosticPackBridge.buildZip(report, page, log);
        check("deterministic output for same input", java.util.Arrays.equals(zip, zip2));

        byte[] empty = DiagnosticPackBridge.buildZip(null, null, null);
        Map<String, String> e2 = readZip(empty);
        check("null report becomes empty", "".equals(e2.get("report.txt")));
        check("null page snapshot becomes {}", "{}".equals(e2.get("page-diagnostic.json")));
        check("null log becomes empty", "".equals(e2.get("tinyasr.log")));
        byte[] blank = DiagnosticPackBridge.buildZip("r", "   ", "l");
        Map<String, String> e3 = readZip(blank);
        check("blank page snapshot becomes {}", "{}".equals(e3.get("page-diagnostic.json")));

        String big = "日志".repeat(5000);
        byte[] bigZip = DiagnosticPackBridge.buildZip(big, "{}", big);
        check("large UTF-8 bundle is compressed", bigZip.length < big.getBytes(StandardCharsets.UTF_8).length);

        System.out.println("DiagnosticPackTest: passed=" + passed + " failed=" + failed);
        if (failed != 0) System.exit(1);
    }
}
