#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Unit tests for the Gradle-free Android Lint wrapper (tools/android_lint.py)."""
import os
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
if HERE not in sys.path:
    sys.path.insert(0, HERE)
import android_lint as al

passed = 0
failed = 0


def check(name, condition, detail=""):
    global passed, failed
    if condition:
        passed += 1
        print("  PASS  " + name)
    else:
        failed += 1
        print("  FAIL  " + name + ((" — " + detail) if detail else ""))


def touch(path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write("stub\n")


def main():
    with tempfile.TemporaryDirectory(prefix="tinyasr-lint-test-") as tmp:
        # --- lint lookup ---
        sdk = os.path.join(tmp, "sdk")
        latest_win = os.path.join(sdk, "cmdline-tools", "latest", "bin", "lint.bat")
        touch(latest_win)
        check("window: finds lint.bat", al.find_lint(sdk, windows=True) == latest_win)
        check("linux: does not treat lint.bat as lint", al.find_lint(sdk, windows=False) is None)
        latest_linux = os.path.join(sdk, "cmdline-tools", "latest", "bin", "lint")
        touch(latest_linux)
        check("linux: finds lint", al.find_lint(sdk, windows=False) == latest_linux)
        check("explicit existing path is returned absolute",
              os.path.isabs(al.find_lint(sdk, explicit=latest_win, windows=True)))
        check("explicit missing path returns None",
              al.find_lint(sdk, explicit=os.path.join(tmp, "nope"), windows=True) is None)

        sdk2 = os.path.join(tmp, "sdk2")
        old_linux = os.path.join(sdk2, "cmdline-tools", "16.0", "bin", "lint")
        touch(old_linux)
        check("fallback: finds non-latest cmdline-tools without suffix",
              al.find_lint(sdk2, windows=False) == old_linux)
        tools_win = os.path.join(sdk2, "tools", "bin", "lint.bat")
        touch(tools_win)
        check("fallback: finds legacy tools/bin/lint.bat",
              al.find_lint(sdk2, windows=True) == tools_win)
        check("missing SDK: returns None", al.find_lint(os.path.join(tmp, "nosdk")) is None)

        # --- platform jar lookup ---
        jar = os.path.join(sdk, "platforms", "android-35", "android.jar")
        touch(jar)
        check("finds compile SDK platform jar", al.find_platform_jar(sdk, 35) == jar)
        check("missing platform jar returns None", al.find_platform_jar(sdk, 34) is None)

        # --- manifest preparation ---
        src = '<?xml version="1.0" encoding="utf-8"?>\n<manifest xmlns:android="x" package="p">\n    <application />\n</manifest>\n'
        prepared = al.manifest_for_lint(src, 26, 35)
        check("manifest: inserts uses-sdk", '<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35" />' in prepared)
        check("manifest: insert follows manifest start tag",
              prepared.index("<uses-sdk") > prepared.index("<manifest") and prepared.index("<uses-sdk") < prepared.index("<application"))
        check("manifest: keeps original content", prepared.replace('\n    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35" />', '', 1) == src)
        existing = src.replace('<application />', '<uses-sdk android:minSdkVersion="24" /><application />')
        check("manifest: existing uses-sdk left unchanged", al.manifest_for_lint(existing, 26, 35) == existing)
        for label, args in (("missing manifest root", ("<resources />", 26, 35)),
                            ("zero minSdk", (src, 0, 35)),
                            ("zero targetSdk", (src, 26, 0)),
                            ("bool SDK", (src, True, 35))):
            try:
                al.manifest_for_lint(*args)
                check("manifest: rejects " + label, False, "no ValueError")
            except ValueError:
                check("manifest: rejects " + label, True)

        # --- report parsing / counting ---
        xml_path = os.path.join(tmp, "lint.xml")
        with open(xml_path, "w", encoding="utf-8") as fh:
            fh.write('''<?xml version="1.0" encoding="UTF-8"?>
<issues format="6" by="lint 16.0.0">
  <issue id="NewApi" severity="Error" message="Call requires API level 33">
    <location file="app/src/main/java/A.java" line="12" column="4" />
  </issue>
  <issue id="SetTextI18n" severity="Warning" message="Avoid concatenation">
    <location file="app/src/main/java/B.java" line="7" />
  </issue>
  <issue id="PrivateApi" severity="Fatal" message="Internal API" />
  <issue id="UnusedResources" severity="Information" message="Unused" />
</issues>
''')
        issues = al.parse_report(xml_path)
        check("report: parses all four issues", len(issues) == 4)
        check("report: keeps id/severity/message", issues[0]["id"] == "NewApi" and issues[0]["severity"] == "Error" and issues[0]["message"].startswith("Call requires"))
        check("report: formats file:line location", issues[0]["location"].endswith("A.java:12"))
        check("report: warning with line", issues[1]["location"].endswith("B.java:7"))
        check("report: issue without location", issues[2]["location"] == "")
        errors, warnings, total = al.count_issues(issues)
        check("count: Error and Fatal count as errors", errors == 2)
        check("count: warnings counted", warnings == 1)
        check("count: total includes information", total == 4)
        check("count: empty report", al.count_issues([]) == (0, 0, 0))

        # --- command construction ---
        cmd = al.build_lint_command("lint.bat", sdk, jar, "java", "res", "proj", 35, "t.txt", "r.xml")
        check("command: starts with lint executable", cmd[0] == "lint.bat")
        check("command: includes exitcode flag", "--exitcode" in cmd)
        check("command: includes sdk home", "--sdk-home" in cmd and cmd[cmd.index("--sdk-home") + 1] == sdk)
        check("command: passes compile SDK 35", cmd[cmd.index("--compile-sdk-version") + 1] == "35")
        check("command: passes sources and resources", cmd[cmd.index("--sources") + 1] == "java" and cmd[cmd.index("--resources") + 1] == "res")
        check("command: passes platform jar classpath", cmd[cmd.index("--classpath") + 1] == jar)
        check("command: writes text and xml reports", cmd[cmd.index("--text") + 1] == "t.txt" and cmd[cmd.index("--xml") + 1] == "r.xml")
        check("command: project dir is last", cmd[-1] == "proj")

    print("ANDROID_LINT_TESTS_OK passed=%d failed=%d" % (passed, failed) if failed == 0
          else "ANDROID_LINT_TESTS_FAILED passed=%d failed=%d" % (passed, failed))
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
