#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Validates that the shipped model manifest matches the model allow-list.

Checks (all must pass before shipping):
  1. assets/model-manifest.json parses and has repository/revision/files.
  2. Every AllowedModels.FILES entry has exactly one manifest entry, and vice versa.
  3. Each entry has size > 0 and a 64-char lowercase hex SHA-256.
  4. The pinned revision in the manifest equals WebAssetServer.HF_REVISION.
Exit code 0 = ok, 1 = problems (printed).
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JAVA = os.path.join(ROOT, "app", "src", "main", "java", "com", "tinyasr", "mobile")
MANIFEST = os.path.join(ROOT, "app", "src", "main", "assets", "model-manifest.json")

def allowed_files():
    src = open(os.path.join(JAVA, "AllowedModels.java"), encoding="utf-8").read()
    block = src[src.index("FILES = {"):]
    return re.findall(r'"([^"]+)"', block)

def server_revision():
    src = open(os.path.join(JAVA, "WebAssetServer.java"), encoding="utf-8").read()
    m = re.search(r'HF_REVISION\s*=\s*"([0-9a-f]{40})"', src)
    return m.group(1) if m else None

def main():
    problems = []
    if not os.path.isfile(MANIFEST):
        print("FAIL: missing", MANIFEST)
        return 1
    try:
        man = json.load(open(MANIFEST, encoding="utf-8"))
    except Exception as e:
        print("FAIL: cannot parse manifest:", e)
        return 1

    files = man.get("files")
    if not isinstance(files, dict) or not files:
        problems.append("manifest.files missing/empty")
        files = {}

    allowed = allowed_files()
    if len(allowed) != 41:
        problems.append("AllowedModels.FILES should list 41 files, found %d" % len(allowed))

    missing = sorted(set(allowed) - set(files))
    extra = sorted(set(files) - set(allowed))
    if missing:
        problems.append("manifest missing %d entr(ies): %s" % (len(missing), ", ".join(missing[:6])))
    if extra:
        problems.append("manifest has %d unknown entr(ies): %s" % (len(extra), ", ".join(extra[:6])))

    bad_size, bad_sha = [], []
    for name, meta in files.items():
        size = meta.get("size")
        sha = str(meta.get("sha256", ""))
        if not isinstance(size, int) or size <= 0:
            bad_size.append(name)
        if not re.fullmatch(r"[0-9a-f]{64}", sha):
            bad_sha.append(name)
    if bad_size:
        problems.append("invalid size for %d file(s): %s" % (len(bad_size), ", ".join(bad_size[:6])))
    if bad_sha:
        problems.append("invalid sha256 for %d file(s): %s" % (len(bad_sha), ", ".join(bad_sha[:6])))

    rev_manifest = str(man.get("revision", ""))
    rev_server = server_revision()
    if not re.fullmatch(r"[0-9a-f]{40}", rev_manifest):
        problems.append("manifest.revision is not a 40-char commit id: %r" % rev_manifest)
    if not rev_server:
        problems.append("cannot read HF_REVISION from WebAssetServer.java")
    elif rev_manifest != rev_server:
        problems.append("revision mismatch: manifest=%s server=%s" % (rev_manifest, rev_server))

    total = sum(m.get("size", 0) for m in files.values())
    print("manifest entries=%d allowed=%d total=%.2f MiB revision=%s"
          % (len(files), len(allowed), total / 1048576.0, rev_manifest[:12]))

    if problems:
        print("MANIFEST_CHECK_FAILED")
        for p in problems:
            print("  - " + p)
        return 1
    print("MANIFEST_CHECK_OK")
    return 0

if __name__ == "__main__":
    sys.exit(main())
