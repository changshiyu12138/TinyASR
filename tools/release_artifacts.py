#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Generate and verify release compliance artifacts for TinyASR Android.

The release gate (tools/ci.ps1) calls this after the APK has been built and checked:

  * checks SPDX and copyright headers in every project-owned .java/.py/.ps1 source;
  * builds a deterministic source package (fixed timestamps, sorted entries) containing the
    Android project and the patched upstream TinyASR source snapshot, plus SOURCE-README.md
    and SOURCE-MANIFEST.sha256, and builds it twice to require byte-identical results;
  * writes dist/TinyASR-Android-<version>-release.json with hashes/sizes of the APK, source
    package, WASM binaries, generated pages, model manifest and upstream patches, then
    re-reads and verifies it against freshly computed values.

Usage:
  python tools/release_artifacts.py                # SPDX + source package + release manifest
  python tools/release_artifacts.py --check-spdx   # only the header check
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import sys
import tempfile
import zipfile

ROOT_DEFAULT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SPDX_ID = "GPL-3.0-or-later"
SPDX_LINE = "SPDX-License-Identifier: " + SPDX_ID
COPYRIGHT_LINE = "Copyright (C) 2026 TinyASR Android contributors"
UPSTREAM_BASE_COMMIT = "39021c5372df3d311c9968583c60331e03ab097b"
UPSTREAM_REPOSITORY = "dkaraush/tinyasr"
ZIP_DATE = (1980, 1, 1, 0, 0, 0)

ANDROID_TOP_FILES = (
    ".gitignore",
    "AGENTS.md",
    "build-apk.ps1",
    "CHANGELOG.md",
    "CHANGELOG_en.md",
    "CHANGES.md",
    "CHANGES_en.md",
    "DEVICE-VALIDATION.md",
    "LICENSE",
    "OPTIMIZATION-PLAN.md",
    "PRIVACY.md",
    "PRIVACY_en.md",
    "README.md",
    "TEST-REPORT.md",
    "THIRD_PARTY_NOTICES.md",
)
ANDROID_DIRS = ("app/src", "docs", "tools", ".github")
UPSTREAM_TOP_FILES = ("Cargo.toml", "Cargo.lock", "LICENSE", "README.md")
UPSTREAM_DIRS = ("src", "include", "web")
SKIP_DIRS = {".git", "__pycache__", "node_modules", "target", "models", ".gradle", ".idea"}
SKIP_SUFFIXES = (".pyc", ".pyo")


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def _posix_rel(path, base):
    return os.path.relpath(path, base).replace(os.sep, "/")


def version_from_build_script(path):
    """Read the VersionName/VersionCode defaults from build-apk.ps1."""
    text = open(path, encoding="utf-8-sig").read()
    name = re.search(r"\[string\]\$VersionName\s*=\s*'([^']+)'", text)
    code = re.search(r"\[int\]\$VersionCode\s*=\s*(\d+)", text)
    if not name or not code:
        raise ValueError("cannot read version defaults from " + path)
    return name.group(1), int(code.group(1))


def owned_source_files(root):
    """Project-owned .java/.py/.ps1 files that must carry the SPDX header."""
    found = []
    java_root = os.path.join(root, "app", "src", "main", "java")
    for dirpath, dirnames, filenames in os.walk(java_root):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        found.extend(os.path.join(dirpath, f) for f in sorted(filenames) if f.endswith(".java"))
    tools_root = os.path.join(root, "tools")
    for dirpath, dirnames, filenames in os.walk(tools_root):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for f in sorted(filenames):
            if f.endswith((".py", ".ps1", ".java")):
                found.append(os.path.join(dirpath, f))
    found.append(os.path.join(root, "build-apk.ps1"))
    return sorted(set(found), key=lambda p: _posix_rel(p, root))


def check_spdx(root):
    """Return (files, issues); issues is a list of (relative path, problem)."""
    files = owned_source_files(root)
    issues = []
    for path in files:
        rel = _posix_rel(path, root)
        try:
            head = open(path, encoding="utf-8-sig").read().splitlines()[:4]
        except OSError as e:
            issues.append((rel, "unreadable: %s" % e))
            continue
        if not any(SPDX_LINE in line for line in head):
            issues.append((rel, "missing " + SPDX_LINE + " in the first 4 lines"))
        if not any(COPYRIGHT_LINE in line for line in head):
            issues.append((rel, "missing copyright line in the first 4 lines"))
    return files, issues


def _walk_into(base, rel, arc_prefix, out, required=True):
    """Map files under base/rel into out[arc_prefix + relative POSIX path] = absolute path."""
    full = os.path.join(base, *rel.split("/"))
    if os.path.isfile(full):
        out[arc_prefix + rel] = full
        return
    if not os.path.isdir(full):
        if required:
            raise FileNotFoundError("source package input missing: " + full)
        return
    for dirpath, dirnames, filenames in os.walk(full):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for name in sorted(filenames):
            if name.endswith(SKIP_SUFFIXES) or name in ("Thumbs.db", ".DS_Store"):
                continue
            path = os.path.join(dirpath, name)
            out[arc_prefix + _posix_rel(path, base)] = path


def _source_readme(version_name, version_code):
    return "\n".join([
        "# TinyASR Android %s source package" % version_name,
        "",
        "Corresponding source for `TinyASR-Android-%s.apk` (versionCode %d)." % (version_name, version_code),
        "Released under GPL-3.0-or-later; see the license and notice documents in `tinyasr-android/`.",
        "",
        "## Layout",
        "",
        "- `tinyasr-android/` - the Android application project (native Java shell, tools, tests, docs,",
        "  generated web assets/WASM binaries, model manifest, license documents).",
        "- `tinyasr/` - the patched upstream TinyASR engine source snapshot (Rust library, C ABI header,",
        "  web demo template, `web/wasm` crate, `web/build.sh` and WASM binaries).",
        "- `SOURCE-MANIFEST.sha256` - SHA-256 of every other file in this archive, relative to the archive root.",
        "",
        "The upstream snapshot is based on %s commit `%s` plus the patches in" % (UPSTREAM_REPOSITORY, UPSTREAM_BASE_COMMIT),
        "`tinyasr-android/tools/patches/` (v1.6.2 `tinyasr-session-overdue.patch` and v1.6.6",
        "`tinyasr-session-commit.patch`). The model weights are not source code and are not included;",
        "`tinyasr-android/app/src/main/assets/model-manifest.json` pins their names, sizes and SHA-256.",
        "The release signing keystore and its passwords are not included.",
        "",
        "## Reproducing the APK",
        "",
        "Requirements: Windows PowerShell 5.1+ or PowerShell 7 (Windows/Linux/macOS), JDK 17+,",
        "Android SDK platform 35 and build-tools 35.0.0, Python 3. For Android Lint install",
        "cmdline-tools;latest. Node.js, Playwright with Chrome and the model fixtures are needed for",
        "the full test gate (E2E can be skipped with `-SkipE2e` when no WAV/model fixtures are available).",
        "The host gate and signed APK build have been exercised on Windows and Linux with PowerShell 7;",
        "macOS is untested.",
        "",
        "From `tinyasr-android/`:",
        "",
        "```powershell",
        "$env:TINYASR_KS_PATH = '<path to your release keystore>'",
        "$env:TINYASR_KS_PASS = '<password>'",
        "# Windows PowerShell:",
        "powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools\\ci.ps1 -CheckRepro",
        "# PowerShell 7 on Windows/Linux/macOS:",
        "pwsh -NoProfile -File tools/ci.ps1 -CheckRepro",
        "```",
        "",
        "`ci.ps1` runs the web-patch contract, JVM tests + model manifest check, Chrome E2E, the signed",
        "APK build (twice with `-CheckRepro`), APK verification and the release-artifact gate. Optional",
        "`-WithLint` runs wrapper self-tests and Android Lint (fails on errors, reports warnings);",
        "`-SmokeAvd <avd>` runs the emulator smoke; `-SkipE2e` skips host E2E. The official model fixtures",
        "for E2E can be downloaded with `python tools/fetch_ci_models.py --dest <dir>` and passed via",
        "`-ModelsDir <dir>`. The Android build uses the WASM binaries already present in",
        "`app/src/main/assets/web/`, so the APK can be rebuilt without a Rust toolchain. With the same",
        "JDK/SDK/build-tools versions and signing key, the APK build stages are byte-reproducible; the",
        "release manifest records the exact bytes of the published APK. The hosted GitHub Actions",
        "workflow runs host checks on Windows and Ubuntu plus an ephemeral-key APK smoke on Ubuntu;",
        "`-SkipReleaseArtifacts` is needed there because the upstream source snapshot is not checked out.",
        "",
        "## Rebuilding the WASM binaries",
        "",
        "The single-threaded binaries (`tinyasr.wasm`, `tinyasr-relaxed.wasm`) were built from",
        "`tinyasr/` with stable Rust 1.95 and target `wasm32-unknown-unknown`:",
        "",
        "```powershell",
        "$env:RUSTFLAGS = '-C target-feature=+simd128'",
        "cargo build --manifest-path web\\wasm\\Cargo.toml --release --target wasm32-unknown-unknown --target-dir target\\wasm-fix",
        "$env:RUSTFLAGS = '-C target-feature=+simd128,+relaxed-simd'",
        "cargo build --manifest-path web\\wasm\\Cargo.toml --release --target wasm32-unknown-unknown --target-dir target\\wasm-fix-relaxed",
        "```",
        "",
        "The outputs are `target/wasm-fix/wasm32-unknown-unknown/release/tinyasr_web.wasm` and the",
        "relaxed counterpart. Rust embeds source paths into the WASM, so rebuilding from a different",
        "checkout path or with another toolchain can change the binary hash even though the source is",
        "identical; the Android APK does not depend on rebuilding WASM. Details are in",
        "`tinyasr-android/docs/DEVELOPMENT.md` and `tinyasr-android/TEST-REPORT.md`.",
        "",
        "## Verification",
        "",
        "- Check the files in this archive against `SOURCE-MANIFEST.sha256`.",
        "- The release manifest published next to the APK (`TinyASR-Android-%s-release.json`) lists" % version_name,
        "  the size and SHA-256 of the APK, this source archive, the WASM binaries, generated pages,",
        "  model manifest and upstream patches.",
        "- The project's detailed verification record, limits and pending real-device checks are in",
        "  `tinyasr-android/TEST-REPORT.md`, `tinyasr-android/DEVICE-VALIDATION.md` and `tinyasr-android/README.md`.",
        "",
    ])


def _write_deterministic_zip(out_path, payload):
    with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for arc in sorted(payload):
            zi = zipfile.ZipInfo(arc, date_time=ZIP_DATE)
            zi.compress_type = zipfile.ZIP_DEFLATED
            zi.external_attr = (0o100644 & 0xFFFF) << 16
            zi.internal_attr = 0
            zi.create_system = 3
            zf.writestr(zi, payload[arc], compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)


def _build_source_payload(root, upstream_root, version_name, version_code):
    prefix = "TinyASR-Android-%s-source" % version_name
    amap = {}
    for rel in ANDROID_TOP_FILES:
        full = os.path.join(root, *rel.split("/"))
        if not os.path.isfile(full):
            raise FileNotFoundError("source package input missing: " + full)
        amap[prefix + "/tinyasr-android/" + rel] = full
    for rel in ANDROID_DIRS:
        _walk_into(root, rel, prefix + "/tinyasr-android/", amap)
    for rel in UPSTREAM_TOP_FILES:
        full = os.path.join(upstream_root, *rel.split("/"))
        if not os.path.isfile(full):
            raise FileNotFoundError("upstream source package input missing: " + full)
        amap[prefix + "/tinyasr/" + rel] = full
    for rel in UPSTREAM_DIRS:
        _walk_into(upstream_root, rel, prefix + "/tinyasr/", amap)
    payload = {}
    for arc in sorted(amap):
        with open(amap[arc], "rb") as f:
            payload[arc] = f.read()
    readme_arc = prefix + "/SOURCE-README.md"
    payload[readme_arc] = _source_readme(version_name, version_code).encode("utf-8")
    manifest_arc = prefix + "/SOURCE-MANIFEST.sha256"
    lines = []
    for arc in sorted(k for k in payload if k != manifest_arc):
        lines.append("%s  %s" % (sha256_bytes(payload[arc]), arc[len(prefix) + 1:]))
    payload[manifest_arc] = ("\n".join(lines) + "\n").encode("utf-8")
    return prefix, payload


def verify_source_zip(path, version_name):
    """Verify structure, fixed timestamps, required inputs and the internal SHA-256 manifest."""
    prefix = "TinyASR-Android-%s-source" % version_name
    with zipfile.ZipFile(path, "r") as zf:
        infos = zf.infolist()
        names = [i.filename for i in infos]
        if len(names) != len(set(names)):
            raise ValueError("source package has duplicate entries")
        if names != sorted(names):
            raise ValueError("source package entries are not sorted")
        for i in infos:
            if tuple(i.date_time) != ZIP_DATE:
                raise ValueError("source package entry does not use the fixed timestamp: " + i.filename)
        required = (
            prefix + "/SOURCE-README.md",
            prefix + "/SOURCE-MANIFEST.sha256",
            prefix + "/tinyasr-android/build-apk.ps1",
            prefix + "/tinyasr-android/tools/ci.ps1",
            prefix + "/tinyasr-android/tools/release_artifacts.py",
            prefix + "/tinyasr/Cargo.toml",
            prefix + "/tinyasr/web/wasm/src/lib.rs",
        )
        for arc in required:
            if arc not in names:
                raise ValueError("source package is missing " + arc)
        for arc in names:
            parts = arc.split("/")
            if any(p in SKIP_DIRS for p in parts) or arc.endswith(SKIP_SUFFIXES):
                raise ValueError("source package contains an excluded path: " + arc)
        manifest_lines = zf.read(prefix + "/SOURCE-MANIFEST.sha256").decode("utf-8").splitlines()
        listed = set()
        for line in manifest_lines:
            m = re.fullmatch(r"([0-9a-f]{64})  (.+)", line)
            if not m:
                raise ValueError("malformed SOURCE-MANIFEST.sha256 line: " + line)
            digest, rel = m.groups()
            arc = prefix + "/" + rel
            if arc in listed:
                raise ValueError("duplicate manifest entry: " + rel)
            listed.add(arc)
            actual = sha256_bytes(zf.read(arc))
            if actual != digest:
                raise ValueError("manifest mismatch for " + rel)
        expected = set(names) - {prefix + "/SOURCE-MANIFEST.sha256"}
        if listed != expected:
            extra = sorted(listed - expected)
            missing = sorted(expected - listed)
            raise ValueError("manifest file set mismatch (extra=%r, missing=%r)" % (extra, missing))
        return len(names)


def _build_source_zip_once(root, upstream_root, version_name, version_code, out_path):
    _prefix, payload = _build_source_payload(root, upstream_root, version_name, version_code)
    _write_deterministic_zip(out_path, payload)


def make_source_package(root, upstream_root, version_name, version_code, out_dir):
    """Build the source package twice, require identical bytes, verify it, then publish it."""
    if not os.path.isdir(upstream_root):
        raise FileNotFoundError("upstream TinyASR directory not found: " + upstream_root)
    os.makedirs(out_dir, exist_ok=True)
    out = os.path.join(out_dir, "TinyASR-Android-%s-source.zip" % version_name)
    with tempfile.TemporaryDirectory(prefix="tinyasr-source-") as td:
        a = os.path.join(td, "a.zip")
        b = os.path.join(td, "b.zip")
        _build_source_zip_once(root, upstream_root, version_name, version_code, a)
        _build_source_zip_once(root, upstream_root, version_name, version_code, b)
        ha, hb = sha256_file(a), sha256_file(b)
        if ha != hb:
            raise RuntimeError("source package is not deterministic (%s != %s)" % (ha, hb))
        entries = verify_source_zip(a, version_name)
        shutil.copyfile(a, out)
    if sha256_file(out) != ha:
        raise RuntimeError("source package copy verification failed")
    return {"path": out, "file": _posix_rel(out, root), "size": os.path.getsize(out), "sha256": ha, "entries": entries}


def _artifact_entry(root, rel):
    path = os.path.join(root, *rel.split("/"))
    if not os.path.isfile(path):
        raise FileNotFoundError("release artifact missing: " + path)
    return {"file": rel, "size": os.path.getsize(path), "sha256": sha256_file(path)}


def create_release_manifest(root, version_name, version_code, upstream_base_commit=UPSTREAM_BASE_COMMIT):
    files, issues = check_spdx(root)
    if issues:
        raise ValueError("SPDX header check failed before creating the release manifest: %r" % (issues[:4],))
    assets = os.path.join(root, "app", "src", "main", "assets")
    model_rel = "app/src/main/assets/model-manifest.json"
    model = json.load(open(os.path.join(root, *model_rel.split("/")), encoding="utf-8"))
    patches = []
    patch_dir = os.path.join(root, "tools", "patches")
    if os.path.isdir(patch_dir):
        for name in sorted(os.listdir(patch_dir)):
            if name.endswith(".patch"):
                patches.append(_artifact_entry(root, "tools/patches/" + name))
    manifest = {
        "schema": 1,
        "application": "TinyASR Android",
        "versionName": version_name,
        "versionCode": version_code,
        "artifacts": {
            "apk": _artifact_entry(root, "dist/TinyASR-Android-%s.apk" % version_name),
            "sourcePackage": _artifact_entry(root, "dist/TinyASR-Android-%s-source.zip" % version_name),
        },
        "wasm": [
            _artifact_entry(root, "app/src/main/assets/web/" + name)
            for name in ("tinyasr-relaxed.wasm", "tinyasr.wasm")
        ],
        "pages": [
            _artifact_entry(root, "app/src/main/assets/web/" + name)
            for name in ("index.html", "index_en.html")
        ],
        "modelManifest": {
            "file": model_rel,
            "revision": model.get("revision", ""),
            "files": len(model.get("files", {})),
            "sha256": sha256_file(os.path.join(root, *model_rel.split("/"))),
        },
        "upstream": {
            "repository": UPSTREAM_REPOSITORY,
            "baseCommit": upstream_base_commit,
            "snapshot": "patched working tree in the source package (patches listed below)",
        },
        "patches": patches,
        "license": {"spdx": SPDX_ID, "spdxHeaderFiles": len(files)},
    }
    return manifest


def manifest_text(manifest):
    return json.dumps(manifest, ensure_ascii=False, indent=2, sort_keys=True) + "\n"


def write_release_manifest(root, version_name, version_code, manifest=None):
    if manifest is None:
        manifest = create_release_manifest(root, version_name, version_code)
    out = os.path.join(root, "dist", "TinyASR-Android-%s-release.json" % version_name)
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        f.write(manifest_text(manifest))
    return out


def verify_release_manifest(root, version_name, version_code):
    """Recompute and compare the published manifest; returns (ok, reason)."""
    path = os.path.join(root, "dist", "TinyASR-Android-%s-release.json" % version_name)
    try:
        published = json.load(open(path, encoding="utf-8"))
        expected = create_release_manifest(root, version_name, version_code)
    except Exception as e:
        return False, str(e)
    if published != expected:
        return False, "published manifest differs from freshly computed values"
    return True, ""


def run_release(root, upstream_root, version_name, version_code):
    """Run the gate: SPDX headers -> source package -> release manifest -> verification."""
    files, issues = check_spdx(root)
    if issues:
        for rel, problem in issues:
            print("SPDX_MISSING %s: %s" % (rel, problem))
        raise RuntimeError("SPDX header check failed for %d file(s)" % len(issues))
    print("SPDX_OK files=%d license=%s" % (len(files), SPDX_ID))
    dist = os.path.join(root, "dist")
    if not os.path.isdir(dist):
        raise FileNotFoundError("dist directory missing: " + dist)
    src = make_source_package(root, upstream_root, version_name, version_code, dist)
    print("SOURCE_PACKAGE_OK file=%s size=%d sha256=%s entries=%d" % (src["file"], src["size"], src["sha256"], src["entries"]))
    manifest = create_release_manifest(root, version_name, version_code)
    out = write_release_manifest(root, version_name, version_code, manifest)
    ok, reason = verify_release_manifest(root, version_name, version_code)
    if not ok:
        raise RuntimeError("release manifest verification failed: " + reason)
    print("RELEASE_MANIFEST_OK file=%s size=%d sha256=%s" % (
        _posix_rel(out, root), os.path.getsize(out), sha256_file(out)))
    return src["sha256"], sha256_file(out)


def main(argv=None):
    ap = argparse.ArgumentParser(description="TinyASR Android release compliance artifacts")
    ap.add_argument("--root", default=ROOT_DEFAULT, help="TinyASR Android project root")
    ap.add_argument("--upstream", default=None, help="upstream tinyasr directory (default: <parent>/tinyasr)")
    ap.add_argument("--version-name", default="")
    ap.add_argument("--version-code", type=int, default=0)
    ap.add_argument("--check-spdx", action="store_true", help="only check SPDX headers and exit")
    args = ap.parse_args(argv)
    root = os.path.abspath(args.root)
    if args.check_spdx:
        files, issues = check_spdx(root)
        for rel, problem in issues:
            print("SPDX_MISSING %s: %s" % (rel, problem))
        if issues:
            print("SPDX_FAILED files=%d issues=%d" % (len(files), len(issues)))
            return 1
        print("SPDX_OK files=%d license=%s" % (len(files), SPDX_ID))
        return 0
    version_name, version_code = args.version_name, args.version_code
    if not version_name or version_code <= 0:
        d_name, d_code = version_from_build_script(os.path.join(root, "build-apk.ps1"))
        version_name = version_name or d_name
        version_code = version_code if version_code > 0 else d_code
    upstream = os.path.abspath(args.upstream) if args.upstream else os.path.join(os.path.dirname(root), "tinyasr")
    try:
        run_release(root, upstream, version_name, version_code)
    except Exception as e:
        print("RELEASE_ARTIFACTS_FAILED: %s" % e)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
