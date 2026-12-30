#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Unit tests for tools/release_artifacts.py (no network, no Android SDK required).

Covers SPDX header detection, source-package contents/exclusions/fixed timestamps/byte
determinism, the internal SHA-256 manifest tamper check, and release-manifest values and
verification (including tamper detection). Run: python tools/test_release_artifacts.py
"""
import json
import os
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import release_artifacts as ra  # noqa: E402

JAVA_HDR = (
    "// SPDX-License-Identifier: GPL-3.0-or-later\n"
    "// Copyright (C) 2026 TinyASR Android contributors\n"
)
PY_HDR = (
    "#!/usr/bin/env python3\n"
    "# SPDX-License-Identifier: GPL-3.0-or-later\n"
    "# Copyright (C) 2026 TinyASR Android contributors\n"
)
PS_HDR = (
    "#requires -Version 5.1\n"
    "# SPDX-License-Identifier: GPL-3.0-or-later\n"
    "# Copyright (C) 2026 TinyASR Android contributors\n"
)

PASSED = 0
FAILURES = []


def check(name, condition, detail=""):
    global PASSED
    if condition:
        PASSED += 1
    else:
        FAILURES.append(name)
        print("  FAIL  %s%s" % (name, (" — " + str(detail)) if detail else ""))


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if isinstance(data, str):
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(data)
    else:
        with open(path, "wb") as f:
            f.write(data)


def read_bytes(path):
    with open(path, "rb") as f:
        return f.read()


def make_project(base):
    root = os.path.join(base, "tinyasr-android")
    upstream = os.path.join(base, "tinyasr")
    for name in ra.ANDROID_TOP_FILES:
        write(os.path.join(root, name), "# top-level document %s\n" % name)
    write(os.path.join(root, "build-apk.ps1"),
          PS_HDR + "[string]$VersionName = '9.9.9',\n[int]$VersionCode = 99,\n")
    java = os.path.join(root, "app", "src", "main", "java", "com", "tinyasr", "mobile")
    write(os.path.join(java, "A.java"), JAVA_HDR + "package com.tinyasr.mobile;\nclass A {}\n")
    write(os.path.join(java, "B.java"), JAVA_HDR + "package com.tinyasr.mobile;\nclass B {}\n")
    write(os.path.join(root, "tools", "ci.ps1"), PS_HDR + "Write-Host 'ci'\n")
    write(os.path.join(root, "tools", "x.py"), PY_HDR + "print('x')\n")
    write(os.path.join(root, "tools", "y.ps1"), PS_HDR + "Write-Host 'y'\n")
    write(os.path.join(root, "tools", "java-tests", "T.java"), JAVA_HDR + "class T {}\n")
    write(os.path.join(root, "tools", "release_artifacts.py"), PY_HDR + "# fixture\n")
    write(os.path.join(root, "tools", "__pycache__", "x.cpython-313.pyc"), b"bytecode")
    write(os.path.join(root, "tools", "patches", "a.patch"), "patch-a\n")
    write(os.path.join(root, "tools", "patches", "b.patch"), "patch-b\n")
    write(os.path.join(root, "docs", "DEVELOPMENT.md"), "# dev\n")
    write(os.path.join(root, ".github", "workflows", "ci.yml"), "name: CI\n")

    assets = os.path.join(root, "app", "src", "main", "assets")
    write(os.path.join(assets, "web", "tinyasr.wasm"), b"wasm-plain")
    write(os.path.join(assets, "web", "tinyasr-relaxed.wasm"), b"wasm-relaxed")
    write(os.path.join(assets, "web", "index.html"), "<html>zh</html>")
    write(os.path.join(assets, "web", "index_en.html"), "<html>en</html>")
    write(os.path.join(assets, "model-manifest.json"), json.dumps({
        "version": 1, "repository": "fixture", "revision": "abcdef",
        "files": {"a": {"size": 1}, "b": {"size": 2}},
    }) + "\n")
    write(os.path.join(root, "dist", "TinyASR-Android-9.9.9.apk"), b"fake-apk-bytes")

    for name in ra.UPSTREAM_TOP_FILES:
        write(os.path.join(upstream, name), "upstream %s\n" % name)
    for rel in ra.UPSTREAM_DIRS:
        os.makedirs(os.path.join(upstream, rel), exist_ok=True)
    write(os.path.join(upstream, "src", "lib.rs"), "// engine\n")
    write(os.path.join(upstream, "web", "index.html"), "<html>upstream</html>")
    write(os.path.join(upstream, "web", "wasm", "src", "lib.rs"), "// wasm wrapper\n")
    write(os.path.join(upstream, "models", "big.bin"), b"excluded model")
    write(os.path.join(upstream, "target", "out.bin"), b"excluded build output")
    write(os.path.join(upstream, ".git", "config"), "excluded vcs metadata")
    write(os.path.join(upstream, "web", "node_modules", "dep.js"), "excluded dependency")
    write(os.path.join(upstream, "web", "__pycache__", "z.pyc"), b"excluded bytecode")
    return root, upstream


def test_spdx(base):
    root, _upstream = make_project(base)
    files, issues = ra.check_spdx(root)
    rels = {ra._posix_rel(p, root) for p in files}
    check("spdx: clean fixture passes", issues == [], issues)
    check("spdx: scans app java, tools py/ps1/java and build-apk.ps1",
          {"build-apk.ps1", "app/src/main/java/com/tinyasr/mobile/A.java",
           "tools/x.py", "tools/y.ps1", "tools/java-tests/T.java"} <= rels, sorted(rels))
    check("spdx: does not scan caches or bytecode", "tools/__pycache__/x.cpython-313.pyc" not in rels)
    check("spdx: version defaults are read from build-apk.ps1",
          ra.version_from_build_script(os.path.join(root, "build-apk.ps1")) == ("9.9.9", 99))

    a = os.path.join(root, "app", "src", "main", "java", "com", "tinyasr", "mobile", "A.java")
    saved = read_bytes(a)
    write(a, "package com.tinyasr.mobile;\nclass A {}\n")
    _files, issues = ra.check_spdx(root)
    check("spdx: missing header is reported", any(r.endswith("A.java") for r, _m in issues), issues)
    write(a, JAVA_HDR + "package com.tinyasr.mobile;\nclass A {}\n")
    _files, issues = ra.check_spdx(root)
    check("spdx: restored header passes again", issues == [], issues)
    write(a, saved)

    x = os.path.join(root, "tools", "x.py")
    saved_x = read_bytes(x)
    write(x, "#!/usr/bin/env python3\n# one\n# two\n# three\n" + PY_HDR)
    _files, issues = ra.check_spdx(root)
    check("spdx: header after the first 4 lines is rejected",
          any(r == "tools/x.py" for r, _m in issues), issues)
    write(x, saved_x)

    ci = os.path.join(root, "tools", "release_artifacts.py")
    saved_ci = read_bytes(ci)
    write(ci, PY_HDR)
    _files, issues = ra.check_spdx(root)
    write(ci, saved_ci)
    check("spdx: file with only header lines passes", not any(r == "tools/release_artifacts.py" for r, _m in issues), issues)


def test_source_package(base):
    root, upstream = make_project(base)
    out1 = os.path.join(base, "out1")
    out2 = os.path.join(base, "out2")
    s1 = ra.make_source_package(root, upstream, "9.9.9", 99, out1)
    s2 = ra.make_source_package(root, upstream, "9.9.9", 99, out2)
    check("source: two builds are byte-identical", s1["sha256"] == s2["sha256"] and s1["size"] == s2["size"])
    check("source: entry count stays below the file cap", s1["entries"] > 20 and s1["entries"] < 100000)
    prefix = "TinyASR-Android-9.9.9-source"
    with zipfile.ZipFile(s1["path"]) as zf:
        names = zf.infolist()
        check("source: entries are sorted", [i.filename for i in names] == sorted(i.filename for i in names))
        check("source: fixed timestamps", all(tuple(i.date_time) == ra.ZIP_DATE for i in names))
        by_name = {i.filename: zf.read(i.filename) for i in names}
    for required in (
        prefix + "/SOURCE-README.md",
        prefix + "/SOURCE-MANIFEST.sha256",
        prefix + "/tinyasr-android/build-apk.ps1",
        prefix + "/tinyasr-android/tools/ci.ps1",
        prefix + "/tinyasr-android/tools/release_artifacts.py",
        prefix + "/tinyasr-android/.github/workflows/ci.yml",
        prefix + "/tinyasr-android/app/src/main/assets/web/tinyasr.wasm",
        prefix + "/tinyasr/Cargo.toml",
        prefix + "/tinyasr/src/lib.rs",
        prefix + "/tinyasr/web/wasm/src/lib.rs",
    ):
        check("source: contains " + required.split("/", 1)[1], required in by_name)
    for forbidden in ("models/", "target/", ".git/", "node_modules/", "__pycache__/", ".pyc"):
        check("source: excludes " + forbidden, not any(forbidden in n for n in by_name))
    readme = by_name[prefix + "/SOURCE-README.md"].decode("utf-8")
    check("source: README names version and versionCode", "9.9.9" in readme and "99" in readme)
    check("source: README records upstream base commit", ra.UPSTREAM_BASE_COMMIT in readme)
    check("source: README explains keystore/models are not included",
          "keystore" in readme and "model weights are not source code" in readme)
    manifest = by_name[prefix + "/SOURCE-MANIFEST.sha256"].decode("utf-8").splitlines()
    check("source: manifest lists every payload file",
          len(manifest) == len(by_name) - 1 and all("  " in line for line in manifest))
    check("source: manifest excludes itself",
          not any(line.endswith("SOURCE-MANIFEST.sha256") for line in manifest))

    # Tamper: change one payload file without updating SOURCE-MANIFEST.sha256.
    payload = dict(by_name)
    bad = prefix + "/tinyasr/src/lib.rs"
    payload[bad] = payload[bad] + b"// tampered\n"
    badzip = os.path.join(base, "tampered.zip")
    ra._write_deterministic_zip(badzip, payload)
    try:
        ra.verify_source_zip(badzip, "9.9.9")
        tamper_detected = False
    except ValueError:
        tamper_detected = True
    check("source: manifest tamper is detected", tamper_detected)

    # mtime does not matter; content does.
    touched = os.path.join(root, "docs", "DEVELOPMENT.md")
    saved = read_bytes(touched)
    os.utime(touched, (1000000000, 1000000000))
    s3 = ra.make_source_package(root, upstream, "9.9.9", 99, os.path.join(base, "out3"))
    check("source: input mtime does not change the archive hash", s3["sha256"] == s1["sha256"])
    write(touched, "# changed content\n")
    s4 = ra.make_source_package(root, upstream, "9.9.9", 99, os.path.join(base, "out4"))
    check("source: input content changes the archive hash", s4["sha256"] != s1["sha256"])
    write(touched, saved)
    s5 = ra.make_source_package(root, upstream, "9.9.9", 99, os.path.join(base, "out5"))
    check("source: restoring content restores the archive hash", s5["sha256"] == s1["sha256"])


def test_release_manifest(base):
    root, upstream = make_project(base)
    ra.make_source_package(root, upstream, "9.9.9", 99, os.path.join(root, "dist"))
    manifest = ra.create_release_manifest(root, "9.9.9", 99)
    apk = manifest["artifacts"]["apk"]
    src = manifest["artifacts"]["sourcePackage"]
    check("manifest: APK file, size and SHA-256",
          apk == {"file": "dist/TinyASR-Android-9.9.9.apk", "size": 14,
                  "sha256": ra.sha256_bytes(b"fake-apk-bytes")}, apk)
    check("manifest: source package file, size and SHA-256",
          src["file"] == "dist/TinyASR-Android-9.9.9-source.zip"
          and src["sha256"] == ra.sha256_file(os.path.join(root, "dist", "TinyASR-Android-9.9.9-source.zip")))
    check("manifest: WASM entries sorted with hashes",
          [w["file"] for w in manifest["wasm"]] ==
          ["app/src/main/assets/web/tinyasr-relaxed.wasm", "app/src/main/assets/web/tinyasr.wasm"]
          and all(len(w["sha256"]) == 64 for w in manifest["wasm"]))
    check("manifest: page entries",
          [p["file"] for p in manifest["pages"]] ==
          ["app/src/main/assets/web/index.html", "app/src/main/assets/web/index_en.html"])
    check("manifest: model manifest revision and file count",
          manifest["modelManifest"]["revision"] == "abcdef" and manifest["modelManifest"]["files"] == 2)
    check("manifest: upstream base commit and both patches",
          manifest["upstream"]["baseCommit"] == ra.UPSTREAM_BASE_COMMIT
          and [p["file"] for p in manifest["patches"]] == ["tools/patches/a.patch", "tools/patches/b.patch"])
    check("manifest: SPDX file count matches the scanner",
          manifest["license"]["spdxHeaderFiles"] == len(ra.check_spdx(root)[0])
          and manifest["license"]["spdx"] == "GPL-3.0-or-later")
    check("manifest: text is deterministic",
          ra.manifest_text(manifest) == ra.manifest_text(ra.create_release_manifest(root, "9.9.9", 99)))
    out = ra.write_release_manifest(root, "9.9.9", 99)
    check("manifest: written file is readable JSON",
          json.load(open(out, encoding="utf-8")) == manifest)
    ok, reason = ra.verify_release_manifest(root, "9.9.9", 99)
    check("manifest: verification passes for untouched artifacts", ok, reason)

    apk_path = os.path.join(root, "dist", "TinyASR-Android-9.9.9.apk")
    saved = read_bytes(apk_path)
    write(apk_path, b"tampered-apk")
    ok, reason = ra.verify_release_manifest(root, "9.9.9", 99)
    check("manifest: APK tamper makes verification fail", not ok and "differ" in reason, reason)
    write(apk_path, saved)
    ok, reason = ra.verify_release_manifest(root, "9.9.9", 99)
    check("manifest: restored APK verifies again", ok, reason)

    os.remove(apk_path)
    try:
        ra.create_release_manifest(root, "9.9.9", 99)
        missing_detected = False
    except FileNotFoundError:
        missing_detected = True
    check("manifest: missing APK is reported", missing_detected)
    write(apk_path, saved)

    # Full CLI path (version inferred from build-apk.ps1).
    rc = ra.main(["--root", root, "--upstream", upstream])
    check("cli: release artifact generation returns 0", rc == 0, rc)
    ok, reason = ra.verify_release_manifest(root, "9.9.9", 99)
    check("cli: generated manifest verifies", ok, reason)


def main():
    with tempfile.TemporaryDirectory(prefix="tinyasr-release-tests-") as tmp:
        for name, fn in (("spdx", test_spdx), ("source", test_source_package), ("manifest", test_release_manifest)):
            sub = os.path.join(tmp, name)
            os.makedirs(sub)
            fn(sub)
    print("")
    if FAILURES:
        print("RELEASE_ARTIFACT_TESTS_FAILED (%d): %s" % (len(FAILURES), "; ".join(FAILURES[:8])))
        return 1
    print("RELEASE_ARTIFACT_TESTS_OK passed=%d" % PASSED)
    return 0


if __name__ == "__main__":
    sys.exit(main())
