#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Unit tests for tools/fetch_ci_models.py (manifest handling and verified local download)."""
import hashlib
import http.server
import json
import os
import sys
import tempfile
import threading

HERE = os.path.dirname(os.path.abspath(__file__))
if HERE not in sys.path:
    sys.path.insert(0, HERE)
import fetch_ci_models as fm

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


class QuietHandler(http.server.SimpleHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass


def main():
    payload = b"hello"
    digest = hashlib.sha256(payload).hexdigest()
    manifest = {
        "repository": "org/repo",
        "revision": "abc123",
        "files": {
            "tiny.bin": {"size": len(payload), "sha256": digest},
            "badsize.bin": {"size": 0, "sha256": digest},
            "badhash.bin": {"size": 5, "sha256": "0" * 64},
            "badformat.bin": {"size": 5, "sha256": "not-a-sha256"},
        },
    }
    check("select: known file", fm.select_files(manifest, ["tiny.bin"]) == [("tiny.bin", manifest["files"]["tiny.bin"])])
    for label, names in (("unknown file", ["nope.bin"]), ("zero size", ["badsize.bin"]), ("bad hash format", ["badformat.bin"])):
        try:
            fm.select_files(manifest, names)
            check("select: rejects " + label, False, "no ValueError")
        except ValueError:
            check("select: rejects " + label, True)
    check("url: includes repository revision and file",
          fm.download_url("https://example.test/", manifest, "tiny.bin") ==
          "https://example.test/org/repo/resolve/abc123/models/tiny.bin")

    with tempfile.TemporaryDirectory(prefix="tinyasr-models-test-") as tmp:
        manifest_path = os.path.join(tmp, "manifest.json")
        with open(manifest_path, "w", encoding="utf-8") as fh:
            json.dump(manifest, fh)
        loaded = fm.load_manifest(manifest_path)
        check("manifest: loads repository/revision/files", loaded["repository"] == "org/repo" and "tiny.bin" in loaded["files"])
        bad_path = os.path.join(tmp, "bad.json")
        with open(bad_path, "w", encoding="utf-8") as fh:
            json.dump({"repository": "o/r"}, fh)
        try:
            fm.load_manifest(bad_path)
            check("manifest: rejects missing fields", False, "no ValueError")
        except ValueError:
            check("manifest: rejects missing fields", True)

        files_dir = os.path.join(tmp, "files")
        os.makedirs(files_dir)
        target = os.path.join(files_dir, "tiny.bin")
        check("state: missing file", fm.file_state(target, manifest["files"]["tiny.bin"]) == (False, 0, ""))
        with open(target, "wb") as fh:
            fh.write(b"hellX")
        ok, size, _ = fm.file_state(target, manifest["files"]["tiny.bin"])
        check("state: wrong hash", not ok and size == 5)
        with open(target, "wb") as fh:
            fh.write(payload)
        ok, size, got = fm.file_state(target, manifest["files"]["tiny.bin"])
        check("state: valid file", ok and size == 5 and got == digest)
        with open(target, "wb") as fh:
            fh.write(b"short")
        check("state: wrong size", not fm.file_state(target, manifest["files"]["tiny.bin"])[0])

        # Local HTTP server acts as a mirror for fetch_one.
        serve_root = os.path.join(tmp, "serve")
        url_path = os.path.join(serve_root, "org", "repo", "resolve", "abc123", "models")
        os.makedirs(url_path)
        with open(os.path.join(url_path, "tiny.bin"), "wb") as fh:
            fh.write(payload)
        with open(os.path.join(url_path, "badhash.bin"), "wb") as fh:
            fh.write(payload)
        handler = lambda *a, **kw: QuietHandler(*a, directory=serve_root, **kw)
        server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        base = "http://127.0.0.1:%d" % server.server_port
        try:
            dest = os.path.join(tmp, "dest")
            status = fm.fetch_one(dest, manifest, "tiny.bin", manifest["files"]["tiny.bin"], [base], retries=1, timeout=5)
            check("fetch: downloads and verifies", status == "downloaded" and open(os.path.join(dest, "tiny.bin"), "rb").read() == payload)
            status = fm.fetch_one(dest, manifest, "tiny.bin", manifest["files"]["tiny.bin"], [base], retries=1, timeout=5)
            check("fetch: skips already valid file", status == "present")
            with open(os.path.join(dest, "tiny.bin"), "wb") as fh:
                fh.write(b"stale")
            status = fm.fetch_one(dest, manifest, "tiny.bin", manifest["files"]["tiny.bin"], [base], retries=1, timeout=5)
            check("fetch: replaces invalid existing file", status == "downloaded" and open(os.path.join(dest, "tiny.bin"), "rb").read() == payload)
            check("fetch: no .part left after success", not os.path.exists(os.path.join(dest, "tiny.bin.part")))
            try:
                fm.fetch_one(dest, manifest, "badhash.bin", manifest["files"]["badhash.bin"], [base], retries=1, timeout=5)
                check("fetch: rejects hash mismatch", False, "no RuntimeError")
            except RuntimeError:
                check("fetch: rejects hash mismatch", True)
            check("fetch: bad download does not create final file", not os.path.exists(os.path.join(dest, "badhash.bin")))
        finally:
            server.shutdown()
            server.server_close()

    print("FETCH_MODELS_TESTS_OK passed=%d failed=%d" % (passed, failed) if failed == 0
          else "FETCH_MODELS_TESTS_FAILED passed=%d failed=%d" % (passed, failed))
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
