#!/usr/bin/env python3
"""Contract tests for the generated Android web page (v1.4.3 release gate).

Two layers:
  1. Regenerate the patched page from the upstream source (if available) into a temp directory
     twice, verify the two generations are byte-identical, and compare with the checked-in
     app/src/main/assets/web/index.html (so a stale page or a changed patch is caught).
  2. Assert that every hook/HTML marker the native shell and the E2E tests rely on is present,
     and that known upstream English placeholders were replaced.

Exit code 0 and "PATCH_TEST_OK" on success; non-zero with "PATCH_TEST_FAILED" otherwise.
"""
import argparse
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile

ROOT_DEFAULT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REQUIRED_MARKERS = [
    # CSP and localization
    '<meta http-equiv="Content-Security-Policy"',
    '<html lang="zh-CN">',
    '<title>TinyASR 离线语音转写</title>',
    '● 开始录音',
    '■ 停止',
    '转写文字会显示在这里',
    # embedded bridge / helpers
    'window.__tinyasrGetPlainText',
    'window.__tinyasrGetTextEncoded',
    'window.__tinyasrOnNativeMicChunk',
    'window.__tinyasrNativeStopRecording',
    'window.__tinyasrImportSharedFile',
    'window.__tinyasrRecordingMeta',
    'window.__tinyasrStartWavPrep',
    'window.__tinyasrWavStatus',
    'window.__tinyasrWavChunk',
    'window.__tinyasrClearWav',
    'window.__tinyasrTimelineData',
    'window.__tinyasrGetTimelineEncoded',
    'window.__tinyasrRecordingTimelineEncoded',
    'window.__tinyasrLastTranscription',
    'window.__tinyasrGetLastTranscriptionEncoded',
    'window.__tinyasrGetContext',
    'window.__tinyasrSetContext',
    'tinyasr_file_set_context',
    'tinyasr_session_set_context',
    'await plain.text()',
    'tinyasrAndroid.onRecordingStopped',
    # timeline rendering + playback follow (v1.4.1 / v1.4.2)
    'window.renderFrozen = function',
    'window.show = function',
    'tlSegments',
    'tlLiveHtml',
    'also after resizes or manual scrolls',
    # DOM / CSS hooks
    'id="out"',
    'id="player"',
    'id="status"',
    'recEl.id = "recState"',
    'infoEl.id = "resultInfo"',
    'id="charCount"',
    'id="save" hidden style="display:none"',
    '#save { display: none !important; }',
]
FORBIDDEN_MARKERS = [
    # untouched upstream English UI strings / dead download button label
    '<button id="mic" class="primary" disabled>● Record</button>',
    '>Transcribe a file…<',
    '<button id="save" hidden>Save audio</button>',
    'Auto-detect language',
    'Transcript appears here. Record, or drop an audio or video file on the page.',
    'navigator.serviceWorker.register("sw.js")',
    '>Clear</button>',
    '■ Stop',
    '● Record',
]
SHOULD_BE_ABSENT_EXACT = [
    'navigator.serviceWorker.register("sw.js")',
]


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def run_generator(root, src_web, out_dir):
    gen = os.path.join(root, "tools", "prepare_web_assets.py")
    cmd = [sys.executable, gen, "--src", src_web, "--out", out_dir]
    r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    return r


def node_check_scripts(html):
    node = shutil.which("node")
    if not node:
        return "node not found; script syntax check skipped", True
    scripts = re.findall(r"<script([^>]*)>(.*?)</script>", html, flags=re.S)
    tmp = tempfile.mkdtemp(prefix="tinyasr-js-")
    bad = []
    try:
        for i, (_attrs, code) in enumerate(scripts):
            fn = os.path.join(tmp, "s%d.js" % i)
            with open(fn, "w", encoding="utf-8") as f:
                f.write(code)
            r = subprocess.run([node, "--check", fn], capture_output=True, text=True, errors="replace")
            if r.returncode != 0:
                bad.append("script #%d: %s" % (i, (r.stderr or "").strip()[:300]))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    return ("%d script blocks checked" % len(scripts)), not bad, bad


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--root", default=ROOT_DEFAULT)
    ap.add_argument("--src-web", default=None, help="upstream web directory (default: <parent>/tinyasr/web)")
    ap.add_argument("--skip-node", action="store_true")
    args = ap.parse_args()
    root = os.path.abspath(args.root)
    src_web = args.src_web or os.path.join(os.path.dirname(root), "tinyasr", "web")
    repo_page = os.path.join(root, "app", "src", "main", "assets", "web", "index.html")
    failures = []
    notes = []

    def check(name, ok, detail=""):
        print(("  PASS  " if ok else "  FAIL  ") + name + ((" — " + detail) if detail and not ok else ""))
        if not ok:
            failures.append(name)

    # ---- 1) regeneration determinism + freshness ----
    have_src = os.path.isfile(os.path.join(src_web, "index.html"))
    if have_src:
        t1 = tempfile.mkdtemp(prefix="tinyasr-web-a-")
        t2 = tempfile.mkdtemp(prefix="tinyasr-web-b-")
        try:
            r1 = run_generator(root, src_web, t1)
            r2 = run_generator(root, src_web, t2)
            check("prepare_web_assets.py exits 0 (run 1)", r1.returncode == 0, (r1.stderr or "")[:300])
            check("prepare_web_assets.py exits 0 (run 2)", r2.returncode == 0, (r2.stderr or "")[:300])
            if r1.returncode == 0 and r2.returncode == 0:
                p1 = os.path.join(t1, "index.html")
                p2 = os.path.join(t2, "index.html")
                check("regeneration is deterministic (two runs byte-identical)", sha256(p1) == sha256(p2))
                check("checked-in page matches regenerated page", sha256(p1) == sha256(repo_page),
                      "run: python tools/prepare_web_assets.py")
                for w in ("tinyasr.wasm", "tinyasr-relaxed.wasm"):
                    check("generated %s matches upstream" % w,
                          sha256(os.path.join(t1, w)) == sha256(os.path.join(src_web, w)))
                html = open(p1, encoding="utf-8").read()
                gen_page = p1
            else:
                html = open(repo_page, encoding="utf-8").read()
                gen_page = None
        finally:
            shutil.rmtree(t1, ignore_errors=True)
            shutil.rmtree(t2, ignore_errors=True)
        notes.append("upstream source found: " + src_web)
    else:
        html = open(repo_page, encoding="utf-8").read()
        gen_page = None
        notes.append("upstream source not found (%s); regeneration compare skipped, checked-in page tested" % src_web)

    # ---- 2) contract markers ----
    for m in REQUIRED_MARKERS:
        check("requires marker: " + (m[:70] + ("…" if len(m) > 70 else "")), m in html)
    for m in FORBIDDEN_MARKERS:
        check("forbids upstream/English marker: " + (m[:60] + ("…" if len(m) > 60 else "")), m not in html)
    for m in SHOULD_BE_ABSENT_EXACT:
        check("service worker branch removed", m not in html)

    # ---- 3) JS syntax ----
    if not args.skip_node:
        if gen_page:
            res = node_check_scripts(html)
            if len(res) == 2:
                notes.append(res[0])
            else:
                msg, ok, bad = res
                check("node --check generated scripts (" + msg + ")", ok, "; ".join(bad)[:500])
        else:
            notes.append("node --check skipped (no regenerated page)")

    print("")
    for n in notes:
        print("  note:", n)
    if failures:
        print("PATCH_TEST_FAILED (%d): %s" % (len(failures), "; ".join(failures[:8])))
        return 1
    print("PATCH_TEST_OK page_sha256=%s bytes=%d" % (sha256(repo_page), os.path.getsize(repo_page)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
