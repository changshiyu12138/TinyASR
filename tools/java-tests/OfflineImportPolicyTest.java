// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.OfflineImportPolicyBridge;

/** v1.6.9: JVM checks for offline model archive-name, layout and capacity rules. */
public final class OfflineImportPolicyTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) passed++;
        else { failed++; System.out.println("FAIL  " + name); }
    }

    private static final String[] ALLOWED = {"zh.tzf.gz", "silero_vad.onnx.gz", "tinylar.bin.gz"};

    private static String kind(String raw) {
        return OfflineImportPolicyBridge.classify(raw, ALLOWED)[0];
    }

    private static String[] cls(String raw) {
        return OfflineImportPolicyBridge.classify(raw, ALLOWED);
    }

    public static void main(String[] args) {
        String[] r = cls("zh.tzf.gz");
        check("root allowed model accepted", r[0].equals("1") && r[1].equals("zh.tzf.gz") && r[2].isEmpty());
        r = cls("models/zh.tzf.gz");
        check("single top-level folder accepted", r[0].equals("1") && r[1].equals("zh.tzf.gz") && r[2].equals("models"));
        r = cls("./zh.tzf.gz");
        check("leading ./ accepted", r[0].equals("1") && r[1].equals("zh.tzf.gz"));
        r = cls("models\\zh.tzf.gz");
        check("backslash normalized to one folder", r[0].equals("1") && r[2].equals("models"));
        check("nested two folders rejected", kind("a/b/zh.tzf.gz").equals("2"));
        check("traversal rejected", kind("../zh.tzf.gz").equals("2"));
        check("nested traversal rejected", kind("models/../zh.tzf.gz").equals("2"));
        check("absolute path rejected", kind("/zh.tzf.gz").equals("2"));
        check("drive path rejected", kind("C:/zh.tzf.gz").equals("2"));
        check("double slash rejected", kind("models//zh.tzf.gz").equals("2"));
        check("directory entry ignored", kind("models/").equals("0"));
        check("__MACOSX metadata ignored", kind("__MACOSX/models/zh.tzf.gz").equals("0"));
        check(".DS_Store ignored", kind(".DS_Store").equals("0"));
        check("nested .DS_Store ignored", kind("models/.DS_Store").equals("0"));
        check("Thumbs.db ignored", kind("Thumbs.db").equals("0"));
        r = cls("README.txt");
        check("unknown regular file rejected as unknown", r[0].equals("2") && r[3].equals("unknown"));
        check("unknown inside folder rejected", kind("models/unknown.gz").equals("2"));
        check("allowed-looking basename in nested folder rejected", kind("models/sub/zh.tzf.gz").equals("2"));

        check("layout root only OK", OfflineImportPolicyBridge.layoutOk(new String[]{"zh.tzf.gz", "silero_vad.onnx.gz"}, ALLOWED));
        check("layout one folder OK", OfflineImportPolicyBridge.layoutOk(new String[]{"models/zh.tzf.gz", "models/silero_vad.onnx.gz"}, ALLOWED));
        check("layout mixed root + folder rejected", !OfflineImportPolicyBridge.layoutOk(new String[]{"zh.tzf.gz", "models/silero_vad.onnx.gz"}, ALLOWED));
        check("layout two folders rejected", !OfflineImportPolicyBridge.layoutOk(new String[]{"a/zh.tzf.gz", "b/silero_vad.onnx.gz"}, ALLOWED));
        check("duplicate model names reported", OfflineImportPolicyBridge.duplicates(new String[]{"zh.tzf.gz", "models/zh.tzf.gz"}, ALLOWED).equals("zh.tzf.gz"));
        check("no duplicates for distinct names", OfflineImportPolicyBridge.duplicates(new String[]{"zh.tzf.gz", "models/silero_vad.onnx.gz"}, ALLOWED).isEmpty());

        check("raw allowed exact name accepted", OfflineImportPolicyBridge.isAllowedFileName("zh.tzf.gz", ALLOWED));
        check("raw path-like name rejected", !OfflineImportPolicyBridge.isAllowedFileName("models/zh.tzf.gz", ALLOWED));
        check("raw unknown name rejected", !OfflineImportPolicyBridge.isAllowedFileName("ems/zh.tzf.gz", ALLOWED));
        check("raw NUL suffix rejected", !OfflineImportPolicyBridge.isAllowedFileName("zh.tzf.gz\0", ALLOWED));

        check("bytesToWrite excludes already cached", OfflineImportPolicyBridge.bytesToWrite(
                new String[]{"zh.tzf.gz=10", "silero_vad.onnx.gz=20"}, new String[]{"zh.tzf.gz"}) == 20);
        check("bytesToWrite handles empty map", OfflineImportPolicyBridge.bytesToWrite(null, null) == 0);
        check("projected cache bytes = current + missing", OfflineImportPolicyBridge.projectedCacheBytes(
                100, new String[]{"a=10", "b=20"}, new String[]{"a"}) == 120);
        check("free space below margin rejected", !OfflineImportPolicyBridge.fitsFreeSpace(100 + 15, 100, 16));
        check("free space exact + margin passes", OfflineImportPolicyBridge.fitsFreeSpace(100 + 16, 100, 16));
        check("unlimited quota always fits", OfflineImportPolicyBridge.fitsQuota(10_000_000_000L, 0));
        check("quota boundary passes", OfflineImportPolicyBridge.fitsQuota(10L * 1024 * 1024, 10));
        check("quota over boundary rejected", !OfflineImportPolicyBridge.fitsQuota(10L * 1024 * 1024 + 1, 10));

        System.out.println("OfflineImportPolicyTest: passed=" + passed + " failed=" + failed);
        if (failed != 0) System.exit(1);
    }
}
