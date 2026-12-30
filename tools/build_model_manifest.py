#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Generate assets/model-manifest.json (size + SHA-256) from the pinned HF model snapshot.

Usage: python tools/build_model_manifest.py <hf_models_dir>
The manifest is what WebAssetServer.java verifies downloads against; it must correspond to the
Hugging Face revision pinned in WebAssetServer.HF_REVISION.
"""
import hashlib, json, os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REVISION = "fd84d0d9d53869464859e521b7e783ddae89f056"

def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: build_model_manifest.py <hf_models_dir>")
    src = sys.argv[1]
    allowed_java = os.path.join(ROOT, "app", "src", "main", "java", "com", "tinyasr", "mobile", "AllowedModels.java")
    names = []
    for line in open(allowed_java, encoding="utf-8"):
        line = line.strip()
        if line.startswith('"') and line.endswith('",'):
            names.append(line[1:-2])
    if len(names) != 41:
        raise SystemExit(f"expected 41 allowed files, got {len(names)}")
    files = {}
    for n in names:
        p = os.path.join(src, n)
        if not os.path.isfile(p):
            raise SystemExit(f"missing model snapshot file: {p}")
        h = hashlib.sha256()
        size = 0
        with open(p, "rb") as f:
            while True:
                b = f.read(4 * 1024 * 1024)
                if not b:
                    break
                h.update(b)
                size += len(b)
        files[n] = {"size": size, "sha256": h.hexdigest()}
    out = os.path.join(ROOT, "app", "src", "main", "assets", "model-manifest.json")
    manifest = {"version": 1, "repository": "TelegramMessenger/TinyASR", "revision": REVISION, "files": files}
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)
        f.write("\n")
    total = sum(v["size"] for v in files.values())
    print("wrote", out, "files:", len(files), "total MiB: %.2f" % (total / 1048576.0))
    for n in ("zh.tzf.gz", "en-ru-uk.tzf.gz", "silero_vad.onnx.gz"):
        if n in files:
            print(n, files[n]["size"], files[n]["sha256"][:16] + "...")

if __name__ == "__main__":
    main()
