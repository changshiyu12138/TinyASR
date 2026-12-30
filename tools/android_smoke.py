#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""First emulator smoke for TinyASR Android (v1.6.9, E-01).

Covers the native shell without network or model downloads:
  install/replace -> clear data -> cold start -> WebView capability preflight -> main page ->
  skip onboarding -> open menu -> open diagnostic log -> verify hint/Refresh -> close -> clean exit.

It intentionally leaves transcription/download UI automation to Chrome E2E and manual device checks.
Requires only Python 3 stdlib, adb and (when --avd is used) the Android emulator.

Examples:
  python tools/android_smoke.py --apk dist/TinyASR-Android-1.6.9.apk --avd tinyasr_test --sdk D:\\tools\\android-sdk
  python tools/android_smoke.py --apk dist/TinyASR-Android-1.6.9.apk --serial emulator-5554 --sdk D:\\tools\\android-sdk
"""
import argparse
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.tinyasr.mobile"
ACTIVITY = PACKAGE + "/.MainActivity"
MAIN_URL = "https://appassets.androidplatform.net/web/index.html"


def find_tool(arg_value, sdk, rel_parts, fallback_name):
    if arg_value:
        p = Path(arg_value)
        if not p.is_file():
            raise RuntimeError("tool not found: %s" % p)
        return str(p)
    candidates = []
    if sdk:
        candidates.append(Path(sdk).joinpath(*rel_parts))
    for env_name in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        base = os.environ.get(env_name)
        if base:
            candidates.append(Path(base).joinpath(*rel_parts))
    for c in candidates:
        if c.is_file():
            return str(c)
    which = shutil.which(fallback_name)
    if which:
        return which
    raise RuntimeError("cannot locate %s; pass --sdk, --adb or --emulator" % fallback_name)


class Smoke:
    def __init__(self, args):
        self.args = args
        self.sdk = args.sdk or os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
        self.adb = find_tool(args.adb, self.sdk, ("platform-tools", "adb.exe" if os.name == "nt" else "adb"), "adb")
        emu_rel = ("emulator", "emulator.exe" if os.name == "nt" else "emulator")
        self.emulator = None
        if args.avd:
            self.emulator = find_tool(args.emulator, self.sdk, emu_rel, "emulator")
        self.serial = args.serial or ("emulator-5554" if args.avd else "")
        self.emulator_proc = None
        self.emulator_log_path = None
        self.emulator_log_file = None
        self.started_emulator = False
        self.total = 0

    def log(self, message):
        print("[smoke] " + message, flush=True)

    def adb_cmd(self, *args, timeout=60, check=False):
        cmd = [self.adb]
        if self.serial:
            cmd += ["-s", self.serial]
        cmd += list(args)
        try:
            p = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                               text=True, encoding="utf-8", errors="replace", timeout=timeout)
        except subprocess.TimeoutExpired as e:
            raise RuntimeError("adb command timed out: %s" % " ".join(args[:3])) from e
        out = (p.stdout or "").strip()
        if check and p.returncode != 0:
            raise RuntimeError("adb failed (%s): %s\n%s" % (p.returncode, " ".join(args[:4]), out[-1200:]))
        return p.returncode, out

    def device_online(self):
        rc, out = self.adb_cmd("get-state", timeout=10)
        return rc == 0 and out.strip() == "device"

    def wait_device(self, timeout):
        deadline = time.time() + timeout
        last = ""
        while time.time() < deadline:
            if self.emulator_proc is not None and self.emulator_proc.poll() is not None:
                raise RuntimeError("emulator exited early (code %s)" % self.emulator_proc.returncode)
            rc, out = self.adb_cmd("get-state", timeout=10)
            last = out
            if rc == 0 and out.strip() == "device":
                rc2, boot = self.adb_cmd("shell", "getprop", "sys.boot_completed", timeout=10)
                if rc2 == 0 and boot.strip() == "1":
                    rc3, pm = self.adb_cmd("shell", "pm", "path", "android", timeout=15)
                    if rc3 == 0 and pm.strip().startswith("package:"):
                        return
            time.sleep(2)
        raise RuntimeError("device %s did not boot within %ss (last=%r)" % (self.serial, timeout, last[-120:]))

    def start_emulator(self):
        log_fd, self.emulator_log_path = tempfile.mkstemp(prefix="tinyasr-smoke-emulator-", suffix=".log")
        self.emulator_log_file = os.fdopen(log_fd, "w", encoding="utf-8", errors="replace")
        cmd = [self.emulator, "-avd", self.args.avd, "-no-window", "-no-audio", "-no-boot-anim",
               "-no-snapshot-save", "-gpu", "swiftshader_indirect"]
        self.log("starting emulator: " + " ".join(cmd))
        self.emulator_proc = subprocess.Popen(cmd, stdin=subprocess.DEVNULL, stdout=self.emulator_log_file,
                                              stderr=subprocess.STDOUT)
        self.started_emulator = True
        self.wait_device(self.args.boot_timeout)

    def stop_emulator(self):
        if self.started_emulator and self.serial and not self.args.keep_emulator:
            self.log("stopping emulator " + self.serial)
            try:
                self.adb_cmd("emu", "kill", timeout=15)
            except Exception:
                pass
            if self.emulator_proc is not None:
                try:
                    self.emulator_proc.wait(timeout=12)
                except Exception:
                    try:
                        self.emulator_proc.terminate()
                    except Exception:
                        pass
        if self.emulator_log_file is not None:
            try:
                self.emulator_log_file.close()
            except Exception:
                pass
        if self.emulator_log_path:
            if self.args.keep_emulator or (not self.started_emulator and False):
                pass
            else:
                # Keep the log on failure (set by caller through retain_log); otherwise remove it.
                if not getattr(self, "failed", False):
                    try:
                        os.unlink(self.emulator_log_path)
                    except OSError:
                        pass

    def require_device(self):
        if self.args.avd:
            # A new emulator always uses the default port unless a serial was explicitly supplied.
            if not self.serial:
                raise RuntimeError("missing serial for emulator")
            if self.device_online():
                raise RuntimeError("an emulator/device is already attached as %s; stop it or use --serial without --avd"
                                   % self.serial)
            self.start_emulator()
        else:
            if not self.serial:
                rc, out = self.adb_cmd("devices", timeout=10)
                devices = []
                if rc == 0:
                    for line in out.splitlines()[1:]:
                        parts = line.split()
                        if len(parts) >= 2 and parts[1] == "device":
                            devices.append(parts[0])
                if not devices:
                    raise RuntimeError("no online adb device; start an emulator or pass --avd/--serial")
                self.serial = devices[0]
            self.wait_device(30)

    def wait_log(self, patterns, timeout, label):
        deadline = time.time() + timeout
        last = ""
        while time.time() < deadline:
            rc, out = self.adb_cmd("logcat", "-d", "-s", "TinyASR:I", timeout=15)
            last = out
            if all(re.search(p, out) for p in patterns):
                return out
            time.sleep(1)
        raise RuntimeError("timed out waiting for %s (log tail: %s)" % (label, last[-800:]))

    def dump_ui(self):
        last = ""
        for _ in range(6):
            rc, out = self.adb_cmd("shell", "uiautomator", "dump", "/sdcard/tinyasr_smoke_ui.xml", timeout=25)
            last = out
            if rc == 0 and "dumped" in out.lower():
                rc2, xml = self.adb_cmd("exec-out", "cat", "/sdcard/tinyasr_smoke_ui.xml", timeout=20)
                if rc2 == 0 and "<hierarchy" in xml:
                    try:
                        root = ET.fromstring(xml)
                    except ET.ParseError:
                        last = xml[:200]
                        time.sleep(0.5)
                        continue
                    nodes = []
                    for n in root.iter("node"):
                        nodes.append({
                            "text": n.attrib.get("text", ""),
                            "desc": n.attrib.get("content-desc", ""),
                            "rid": n.attrib.get("resource-id", ""),
                            "bounds": n.attrib.get("bounds", ""),
                            "cls": n.attrib.get("class", ""),
                        })
                    return nodes
            time.sleep(0.7)
        raise RuntimeError("uiautomator dump failed: %s" % last[-300:])

    @staticmethod
    def norm(s):
        return (s or "").strip().lower()

    def find_text(self, nodes, names, exact=False, contains=False):
        wanted = [self.norm(n) for n in names]
        for n in nodes:
            for value in (n["text"], n["desc"]):
                v = self.norm(value)
                if not v:
                    continue
                if exact and v in wanted:
                    return n
                if contains and any(w in v for w in wanted):
                    return n
                if not exact and not contains and any(v == w for w in wanted):
                    return n
        return None

    def wait_ui(self, predicate, timeout, label):
        deadline = time.time() + timeout
        last = []
        while time.time() < deadline:
            last = self.dump_ui()
            for n in last:
                if predicate(n):
                    return n, last
            time.sleep(0.8)
        sample = "; ".join(sorted({n["text"] or n["desc"] for n in last if n["text"] or n["desc"]})[:14])
        raise RuntimeError("timed out waiting for %s (visible=%s)" % (label, sample[:500]))

    def tap(self, node):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node["bounds"])
        if not m:
            raise RuntimeError("node has no bounds: %r" % node)
        x1, y1, x2, y2 = map(int, m.groups())
        self.adb_cmd("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2), timeout=20)
        self.total += 1

    def dismiss_dialogs(self, timeout=20):
        """Dismiss the offline preparation warning (Back) and skip the first-run guide."""
        names_skip = ["skip", "跳过"]
        names_next = ["next", "下一步"]
        names_done = ["done", "get started", "完成", "开始使用"]
        prep_markers = ["first-time setup incomplete", "model/component preparation failed",
                        "首次准备未完成", "模型/组件准备失败", "the app needs an internet connection",
                        "应用需要联网下载基础组件"]
        deadline = time.time() + timeout
        while time.time() < deadline:
            nodes = self.dump_ui()
            btn = self.find_text(nodes, names_skip, exact=True)
            if btn:
                self.log("dismissing onboarding (skip)")
                self.tap(btn)
                time.sleep(0.8)
                continue
            btn = self.find_text(nodes, names_done, exact=True)
            if btn:
                self.log("dismissing onboarding (done)")
                self.tap(btn)
                time.sleep(0.8)
                continue
            btn = self.find_text(nodes, names_next, exact=True)
            if btn:
                self.log("advancing onboarding")
                self.tap(btn)
                time.sleep(0.6)
                continue
            joined = "\n".join((n["text"] + "\n" + n["desc"]) for n in nodes).lower()
            if any(marker in joined for marker in prep_markers):
                # Fresh emulators without seeded models cannot download offline. The preparation
                # failure AlertDialog is cancelable; dismissing it must not block native diagnostics.
                self.log("dismissing offline preparation warning (Back)")
                self.adb_cmd("shell", "input", "keyevent", "4", timeout=20)
                time.sleep(0.8)
                continue
            # Main controls visible and no onboarding dialog -> nothing to dismiss.
            if any(n["rid"] == PACKAGE + ":id/btn_logs" for n in nodes) and not btn:
                return
            time.sleep(0.7)
        raise RuntimeError("first-run/preparation dialogs did not settle within %ss" % timeout)

    def run(self):
        if not os.path.isfile(self.args.apk):
            raise RuntimeError("APK not found: %s" % self.args.apk)
        self.require_device()
        self.log("device ready: " + self.serial)
        rc, out = self.adb_cmd("install", "-r", self.args.apk, timeout=180)
        if rc != 0 or "Success" not in out:
            raise RuntimeError("adb install failed: " + out[-1000:])
        rc, out = self.adb_cmd("shell", "pm", "clear", PACKAGE, timeout=30)
        if rc != 0 or "Success" not in out:
            raise RuntimeError("pm clear failed: " + out[-500:])
        self.adb_cmd("logcat", "-c", timeout=20)

        rc, out = self.adb_cmd("shell", "am", "start", "-W", "-n", ACTIVITY, timeout=45)
        if rc != 0 or "Error" in out:
            raise RuntimeError("am start failed: " + out[-800:])

        # Native preflight + main page must both be observed in the app log.
        self.wait_log([r"capability preflight passed", re.escape("onPageFinished " + MAIN_URL)],
                      self.args.timeout, "capability preflight + main page")
        self.log("capability preflight passed and main page finished")

        # Dismiss a fresh-install offline preparation warning and the first-run guide if present.
        # The app may have no network/models on a clean emulator; this smoke must still reach the
        # native menu and diagnostics without downloading anything.
        time.sleep(1.0)
        self.dismiss_dialogs()

        # Re-query after onboarding; menu button must be tappable.
        menu, nodes = self.wait_ui(lambda n: n["rid"] == PACKAGE + ":id/btn_logs",
                                   self.args.timeout, "menu button after onboarding")
        self.tap(menu)
        item, nodes = self.wait_ui(
            lambda n: (self.norm(n["text"]).startswith("diagnostic log") or self.norm(n["text"]).startswith("诊断日志"))
            and "refresh" not in self.norm(n["text"]) and "刷新" not in self.norm(n["text"]),
            self.args.timeout, "menu diagnostic entry")
        self.tap(item)

        # Diagnostic dialog: hint, Refresh and Close are the v1.6.8+ signature.
        refresh, nodes = self.wait_ui(
            lambda n: self.norm(n["text"]) in ("refresh", "刷新") or self.norm(n["desc"]) in ("refresh", "刷新"),
            10, "diagnostic Refresh button")
        hint = self.find_text(nodes, ["tag:page-status / level:error"], contains=True)
        if hint is None:
            # The hint may be exposed as a content-desc on some WebView/Android versions.
            joined = " ".join((n["text"] + " " + n["desc"]) for n in nodes)
            if "tag:page-status / level:error" not in joined:
                raise RuntimeError("diagnostic search hint not found in UI dump")
        close, nodes = self.wait_ui(
            lambda n: self.norm(n["text"]) in ("close", "关闭") or self.norm(n["desc"]) in ("close", "关闭"),
            10, "diagnostic Close button")
        self.tap(close)
        time.sleep(0.6)

        # Exit with Back; verify a clean finishing lifecycle in the app log.
        self.adb_cmd("shell", "input", "keyevent", "4", timeout=20)
        deadline = time.time() + 12
        exited = False
        last_log = ""
        while time.time() < deadline:
            rc, last_log = self.adb_cmd("logcat", "-d", "-s", "TinyASR:I", timeout=15)
            if "MainActivity.onDestroy (finishing=true)" in last_log and "clean exit marker saved" in last_log:
                exited = True
                break
            time.sleep(0.7)
        if not exited:
            raise RuntimeError("clean Activity exit markers not observed after Back: " + last_log[-600:])

        # Crash scan across the full log buffer captured for this run.
        rc, full_log = self.adb_cmd("logcat", "-d", "-v", "brief", timeout=25)
        crash = re.search(r"FATAL EXCEPTION|AndroidRuntime:.*(?:FATAL|Process: " + re.escape(PACKAGE) + ")", full_log)
        if crash:
            start = max(0, crash.start() - 200)
            raise RuntimeError("runtime crash found in logcat:\n" + full_log[start:start + 2500])
        self.adb_cmd("shell", "rm", "-f", "/sdcard/tinyasr_smoke_ui.xml", timeout=15)
        self.log("clean exit markers observed; no fatal crash in logcat")
        return "SMOKE_OK package=%s serial=%s ui_actions=%d" % (PACKAGE, self.serial, self.total)


def main():
    ap = argparse.ArgumentParser(description="TinyASR Android emulator smoke (install/start/preflight/diagnostics)")
    ap.add_argument("--apk", required=True, help="path to the built APK")
    ap.add_argument("--avd", default="", help="AVD name; starts a headless emulator (serial defaults to emulator-5554)")
    ap.add_argument("--serial", default="", help="use an already-running adb device; mutually exclusive with --avd start")
    ap.add_argument("--sdk", default="", help="Android SDK root (or use ANDROID_HOME/ANDROID_SDK_ROOT)")
    ap.add_argument("--adb", default="", help="explicit adb executable")
    ap.add_argument("--emulator", default="", help="explicit emulator executable")
    ap.add_argument("--boot-timeout", type=int, default=180)
    ap.add_argument("--timeout", type=int, default=45, help="per-UI/log wait timeout in seconds")
    ap.add_argument("--keep-emulator", action="store_true", help="leave the emulator started by this script running")
    args = ap.parse_args()
    if args.avd and args.serial and args.serial != "emulator-5554":
        ap.error("--avd starts the default emulator-5554; omit --serial or use --serial without --avd")
    smoke = Smoke(args)
    try:
        result = smoke.run()
        print(result, flush=True)
        return 0
    except Exception as e:
        smoke.failed = True
        print("SMOKE_FAILED: %s" % e, file=sys.stderr, flush=True)
        if smoke.emulator_log_path:
            print("emulator log kept at: %s" % smoke.emulator_log_path, file=sys.stderr, flush=True)
        return 1
    finally:
        try:
            smoke.stop_emulator()
        except Exception as e:
            print("SMOKE_CLEANUP_WARNING: %s" % e, file=sys.stderr, flush=True)


if __name__ == "__main__":
    sys.exit(main())
