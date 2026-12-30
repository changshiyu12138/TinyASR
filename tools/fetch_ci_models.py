#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Download and verify the official TinyASR model fixtures for hosted CI.

Only the four models needed by tools/e2e_web_test.py are fetched (the project
itself never bundles model weights).  Each file is pinned by the model manifest
(repository, revision, size and SHA-256), downloaded to a .part file, verified,
and then moved into --dest.  Existing valid files are skipped.

Usage:
  python tools/fetch_ci_models.py --dest "$RUNNER_TEMP/tinyasr-models"
"""
import argparse
import hashlib
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT_DEFAULT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_MANIFEST = os.path.join(ROOT_DEFAULT, "app", "src", "main", "assets", "model-manifest.json")
E2E_FILES = ("en-ru-uk.tzf.gz", "silero_vad.onnx.gz", "tinylid.bin.gz", "tinypar.tpar.gz")
DEFAULT_MIRRORS = (
    "https://hf-mirror.com",
    "https://huggingface.co",
)
CHUNK = 1 << 20


def load_manifest(path):
    with open(path, "r", encoding="utf-8") as fh:
        data = json.load(fh)
    for key in ("repository", "revision", "files"):
        if key not in data:
            raise ValueError("model manifest is missing %s" % key)
    if not isinstance(data["files"], dict) or not data["files"]:
        raise ValueError("model manifest has no files")
    return data


def select_files(manifest, names):
    files = manifest["files"]
    selected = []
    for name in names:
        if name not in files:
            raise ValueError("model %r is not in the manifest" % name)
        entry = files[name]
        if not isinstance(entry.get("size"), int) or entry["size"] <= 0:
            raise ValueError("model %r has an invalid size" % name)
        if not isinstance(entry.get("sha256"), str) or len(entry["sha256"]) != 64:
            raise ValueError("model %r has an invalid sha256" % name)
        selected.append((name, entry))
    return selected


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(CHUNK), b""):
            digest.update(chunk)
    return digest.hexdigest()


def file_state(path, entry):
    """Return (ok, size, sha256) for an existing file; missing file has ok=False."""
    if not os.path.isfile(path):
        return False, 0, ""
    size = os.path.getsize(path)
    if size != entry["size"]:
        return False, size, ""
    digest = sha256_file(path)
    return digest == entry["sha256"], size, digest


def retry_delay(exc, attempt):
    """Seconds to wait before the next attempt; honour Retry-After for rate limits."""
    if isinstance(exc, urllib.error.HTTPError):
        retry_after = exc.headers.get("Retry-After") if exc.headers else None
        if retry_after and retry_after.strip().isdigit():
            return min(int(retry_after.strip()), 60)
    return min(3 ** attempt, 30)


def download_url(base_url, manifest, name):
    repo = urllib.parse.quote(manifest["repository"], safe="/")
    revision = urllib.parse.quote(manifest["revision"], safe="")
    return "%s/%s/resolve/%s/models/%s" % (
        base_url.rstrip("/"), repo, revision, urllib.parse.quote(name, safe=""),
    )


def save_response_to_part(url, part_path, timeout=60):
    req = urllib.request.Request(url, headers={"User-Agent": "tinyasr-ci/1.7"})
    with urllib.request.urlopen(req, timeout=timeout) as response, open(part_path, "wb") as out:
        while True:
            chunk = response.read(CHUNK)
            if not chunk:
                break
            out.write(chunk)


def fetch_one(dest, manifest, name, entry, mirrors, retries=2, timeout=60):
    """Fetch one verified model. Returns 'present', 'downloaded' or raises RuntimeError."""
    path = os.path.join(dest, name)
    ok, size, digest = file_state(path, entry)
    if ok:
        print("[models] present  %s size=%d sha256=%s" % (name, size, digest))
        return "present"
    if os.path.exists(path):
        print("[models] existing %s is invalid (size=%d sha256=%s); redownloading" % (name, size, digest or "n/a"))

    os.makedirs(dest, exist_ok=True)
    part_path = path + ".part"
    errors = []
    for attempt in range(1, retries + 1):
        wait = 0
        for base_url in mirrors:
            url = download_url(base_url, manifest, name)
            try:
                if os.path.exists(part_path):
                    os.remove(part_path)
                print("[models] GET %s (attempt %d)" % (url, attempt))
                save_response_to_part(url, part_path, timeout=timeout)
                ok, size, digest = file_state(part_path, entry)
                if not ok:
                    raise RuntimeError("verification failed (size=%d, sha256=%s; expected size=%d, sha256=%s)" %
                                       (size, digest or "n/a", entry["size"], entry["sha256"]))
                os.replace(part_path, path)
                print("[models] verified %s size=%d sha256=%s" % (name, size, digest))
                return "downloaded"
            except (OSError, RuntimeError, urllib.error.URLError) as exc:
                errors.append("%s: %s" % (url, exc))
                print("[models] attempt failed: %s" % exc)
                wait = max(wait, retry_delay(exc, attempt))
                if os.path.exists(part_path):
                    try:
                        os.remove(part_path)
                    except OSError:
                        pass
        if attempt < retries:
            time.sleep(wait or 1)
    raise RuntimeError("could not fetch %s from any mirror:\n  %s" % (name, "\n  ".join(errors)))


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--dest", required=True, help="directory to place verified model files")
    ap.add_argument("--manifest", default=DEFAULT_MANIFEST)
    ap.add_argument("--files", nargs="+", default=list(E2E_FILES),
                    help="model file names (default: the four E2E fixtures)")
    ap.add_argument("--mirror", action="append", default=None,
                    help="base URL override (repeatable; default: hf-mirror.com then huggingface.co)")
    ap.add_argument("--check-only", action="store_true", help="verify files already in --dest without downloading")
    ap.add_argument("--retries", type=int, default=3, help="attempts per mirror (default: 3)")
    ap.add_argument("--timeout", type=int, default=60, help="per-request timeout seconds (default: 60)")
    args = ap.parse_args()
    if args.retries < 1:
        print("MODELS_FAILED: --retries must be >= 1")
        return 1
    try:
        manifest = load_manifest(args.manifest)
        selected = select_files(manifest, args.files)
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print("MODELS_FAILED: %s" % exc)
        return 1
    dest = os.path.abspath(args.dest)
    mirrors = args.mirror or list(DEFAULT_MIRRORS)
    failed = 0
    for name, entry in selected:
        ok, size, digest = file_state(os.path.join(dest, name), entry)
        if args.check_only:
            if ok:
                print("[models] present  %s size=%d sha256=%s" % (name, size, digest))
            else:
                failed += 1
                print("[models] MISSING/INVALID %s" % name)
            continue
        try:
            fetch_one(dest, manifest, name, entry, mirrors, args.retries, args.timeout)
        except RuntimeError as exc:
            failed += 1
            print("[models] ERROR %s" % exc, file=sys.stderr)
    if failed:
        print("MODELS_FAILED failed=%d dest=%s" % (failed, dest))
        return 1
    print("MODELS_OK files=%d dest=%s" % (len(selected), dest))
    return 0


if __name__ == "__main__":
    sys.exit(main())
