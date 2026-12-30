#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Run Android Lint on the Gradle-free TinyASR Android project.

The project is built directly with aapt2/javac/d8 instead of Gradle, so there is no
Gradle lint task.  The SDK command-line tools still ship standalone ``lint``.  This
wrapper creates a temporary project directory holding a copy of AndroidManifest.xml
with ``<uses-sdk minSdkVersion=... targetSdkVersion=...>`` injected (the real manifest
relies on aapt2 link flags for those values), then runs lint with the app's Java
sources, resources and the platform android.jar.

Errors and fatal issues fail the gate.  Warnings are reported for follow-up but do
not block CI.  A text and XML report are written under build/lint/ for inspection.

Usage:
  python tools/android_lint.py --root . --sdk "$ANDROID_HOME"
"""
import argparse
import collections
import os
import re
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

ROOT_DEFAULT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_MIN_SDK = 26
DEFAULT_TARGET_SDK = 35
DEFAULT_COMPILE_SDK = 35


def find_lint(sdk, explicit=None, windows=None):
    """Return the path of the standalone lint executable, or None."""
    if windows is None:
        windows = os.name == "nt"
    exe = "lint.bat" if windows else "lint"
    if explicit:
        return os.path.abspath(explicit) if os.path.isfile(explicit) else None
    candidates = [
        os.path.join(sdk, "cmdline-tools", "latest", "bin", exe),
        os.path.join(sdk, "tools", "bin", exe),
    ]
    cmdline_tools = os.path.join(sdk, "cmdline-tools")
    if os.path.isdir(cmdline_tools):
        for name in sorted(os.listdir(cmdline_tools), reverse=True):
            candidates.append(os.path.join(cmdline_tools, name, "bin", exe))
    for candidate in candidates:
        if os.path.isfile(candidate):
            return candidate
    return None


def find_platform_jar(sdk, compile_sdk):
    path = os.path.join(sdk, "platforms", "android-%s" % compile_sdk, "android.jar")
    return path if os.path.isfile(path) else None


def manifest_for_lint(text, min_sdk, target_sdk):
    """Copy the manifest for analysis, declaring the SDK levels passed to aapt2 link."""
    if isinstance(min_sdk, bool) or isinstance(target_sdk, bool):
        raise ValueError("SDK levels must be positive integers")
    if not isinstance(min_sdk, int) or not isinstance(target_sdk, int):
        raise ValueError("SDK levels must be positive integers")
    if min_sdk < 1 or target_sdk < 1:
        raise ValueError("SDK levels must be positive integers")
    if re.search(r"<uses-sdk\b", text):
        return text
    match = re.search(r"<manifest\b[^>]*>", text)
    if not match:
        raise ValueError("AndroidManifest.xml has no <manifest> root element")
    declaration = (
        '\n    <uses-sdk android:minSdkVersion="%d" android:targetSdkVersion="%d" />'
        % (min_sdk, target_sdk)
    )
    return text[: match.end()] + declaration + text[match.end():]


def parse_report(xml_path):
    """Parse a lint XML report into simple issue dictionaries."""
    tree = ET.parse(xml_path)
    issues = []
    for node in tree.getroot().iter("issue"):
        location = node.find("location")
        where = ""
        if location is not None:
            where = location.get("file", "")
            if location.get("line"):
                where += ":" + location.get("line")
        issues.append(
            {
                "id": node.get("id", "Unknown"),
                "severity": node.get("severity", "Unknown"),
                "message": node.get("message", ""),
                "location": where,
            }
        )
    return issues


def count_issues(issues):
    errors = sum(1 for issue in issues if issue["severity"] in ("Error", "Fatal"))
    warnings = sum(1 for issue in issues if issue["severity"] == "Warning")
    return errors, warnings, len(issues)


def build_lint_command(lint, sdk, platform_jar, sources, resources, project_dir, compile_sdk,
                       text_report, xml_report):
    return [
        lint,
        "--sdk-home", sdk,
        "--compile-sdk-version", str(compile_sdk),
        "--sources", sources,
        "--resources", resources,
        "--classpath", platform_jar,
        "--text", text_report,
        "--xml", xml_report,
        "--quiet",
        "--exitcode",
        project_dir,
    ]


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--root", default=ROOT_DEFAULT)
    ap.add_argument("--sdk", default=os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or r"D:\tools\android-sdk")
    ap.add_argument("--lint", default=None, help="explicit path to the standalone lint executable")
    ap.add_argument("--min-sdk", type=int, default=DEFAULT_MIN_SDK)
    ap.add_argument("--target-sdk", type=int, default=DEFAULT_TARGET_SDK)
    ap.add_argument("--compile-sdk", type=int, default=DEFAULT_COMPILE_SDK)
    ap.add_argument("--report-dir", default=None,
                    help="directory for lint-results.txt and lint-results.xml (default: <root>/build/lint)")
    ap.add_argument("--timeout", type=int, default=600, help="lint timeout in seconds")
    args = ap.parse_args()

    root = os.path.abspath(args.root)
    sdk = os.path.abspath(args.sdk)
    report_dir = os.path.abspath(args.report_dir or os.path.join(root, "build", "lint"))
    manifest = os.path.join(root, "app", "src", "main", "AndroidManifest.xml")
    java_dir = os.path.join(root, "app", "src", "main", "java")
    res_dir = os.path.join(root, "app", "src", "main", "res")

    lint = find_lint(sdk, args.lint)
    if not lint:
        print("LINT_FAILED: standalone Android lint not found under %s "
              "(install cmdline-tools;latest or pass --lint)" % sdk)
        return 1
    platform_jar = find_platform_jar(sdk, args.compile_sdk)
    if not platform_jar:
        print("LINT_FAILED: platform android.jar not found for compile SDK %s under %s"
              % (args.compile_sdk, sdk))
        return 1
    for label, path in (("manifest", manifest), ("Java sources", java_dir), ("resources", res_dir)):
        if not os.path.exists(path):
            print("LINT_FAILED: missing %s: %s" % (label, path))
            return 1

    os.makedirs(report_dir, exist_ok=True)
    text_report = os.path.join(report_dir, "lint-results.txt")
    xml_report = os.path.join(report_dir, "lint-results.xml")
    for stale in (text_report, xml_report):
        if os.path.exists(stale):
            os.remove(stale)

    temp_dir = tempfile.mkdtemp(prefix="tinyasr-lint-")
    try:
        with open(manifest, "r", encoding="utf-8") as fh:
            manifest_text = fh.read()
        try:
            lint_manifest = manifest_for_lint(manifest_text, args.min_sdk, args.target_sdk)
        except ValueError as exc:
            print("LINT_FAILED: cannot prepare manifest for lint: %s" % exc)
            return 1
        with open(os.path.join(temp_dir, "AndroidManifest.xml"), "w", encoding="utf-8", newline="\n") as fh:
            fh.write(lint_manifest)

        cmd = build_lint_command(
            lint, sdk, platform_jar, java_dir, res_dir, temp_dir, args.compile_sdk,
            text_report, xml_report,
        )
        print("[lint] Android Lint (%s), minSdk=%d targetSdk=%d compileSdk=%d" %
              (os.path.basename(lint), args.min_sdk, args.target_sdk, args.compile_sdk))
        try:
            proc = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                  text=True, encoding="utf-8", errors="replace", timeout=args.timeout)
        except subprocess.TimeoutExpired:
            print("LINT_FAILED: lint timed out after %ss" % args.timeout)
            return 1
        except OSError as exc:
            print("LINT_FAILED: cannot run lint: %s" % exc)
            return 1

        output_tail = (proc.stdout or "").strip()[-1200:]
        if not os.path.isfile(xml_report):
            print("LINT_FAILED: lint produced no XML report (exit %d)" % proc.returncode)
            if output_tail:
                print(output_tail)
            return 1
        try:
            issues = parse_report(xml_report)
        except ET.ParseError as exc:
            print("LINT_FAILED: cannot parse lint XML report: %s" % exc)
            if output_tail:
                print(output_tail)
            return 1

        errors, warnings, total = count_issues(issues)
        counts = collections.Counter(issue["id"] for issue in issues)
        if counts:
            print("[lint] issue ids: " + ", ".join("%s=%d" % item for item in counts.most_common()))
        for issue in issues:
            if issue["severity"] in ("Error", "Fatal"):
                where = (" (%s)" % issue["location"]) if issue["location"] else ""
                print("  %s %s%s: %s" % (issue["severity"].upper(), issue["id"], where, issue["message"]))
        print("[lint] report: %s" % text_report)

        if proc.returncode != 0 or errors:
            print("LINT_FAILED errors=%d warnings=%d issues=%d exit=%d" %
                  (errors, warnings, total, proc.returncode))
            if output_tail and errors == 0:
                print(output_tail)
            return 1
        print("LINT_OK errors=%d warnings=%d issues=%d" % (errors, warnings, total))
        return 0
    finally:
        shutil.rmtree(temp_dir, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main())
