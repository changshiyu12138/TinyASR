#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Generate app/src/main/java/com/tinyasr/mobile/UiText.java from tools/ui_i18n_en.json.

The JSON maps the Chinese source literals (the keys passed to UiText.t) to English.
Run this after editing tools/ui_i18n_en.json; the generated Java class is committed so
the Android build needs no code generation step.
"""
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "tools", "ui_i18n_en.json")
DST = os.path.join(ROOT, "app", "src", "main", "java", "com", "tinyasr", "mobile", "UiText.java")

HEADER = '''// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * v1.6.1: pure-Java lookup for the visible UI language. Chinese source literals are wrapped with
 * UiText.t(...) at the call site; when the effective UI language is English the matching English
 * string is returned, otherwise the original Chinese text is used unchanged.
 *
 * Generated from tools/ui_i18n_en.json by tools/gen_ui_text.py. Do not edit the map by hand.
 */
final class UiText {
    private static volatile String lang = "zh";
    private static final Map<String, String> EN;

    static {
        Map<String, String> m = new HashMap<>(1024);
'''

FOOTER = '''        EN = Collections.unmodifiableMap(m);
    }

    private UiText() { }

    /** Resolve the effective UI language: explicit preference first, otherwise the system language. */
    static String resolve(String pref, String systemLanguage) {
        if ("zh".equals(pref) || "en".equals(pref)) return pref;
        String sys = systemLanguage == null ? "" : systemLanguage.toLowerCase(java.util.Locale.ROOT);
        return sys.startsWith("zh") ? "zh" : "en";
    }

    static void setLanguage(String language) {
        lang = "en".equals(language) ? "en" : "zh";
    }

    static String language() {
        return lang;
    }

    static boolean isEnglish() {
        return "en".equals(lang);
    }

    /** Translate a Chinese source literal for the given language, without changing the current process language. */
    static String translate(String language, String zh) {
        if (zh == null || !"en".equals(language)) return zh;
        String en = EN.get(zh);
        return en != null ? en : zh;
    }

    /** Translate a Chinese source literal for the current process UI language. */
    static String t(String zh) {
        return translate(lang, zh);
    }
}
'''


def java_quote(s):
    return json.dumps(s, ensure_ascii=False)


def main():
    mapping = json.load(open(SRC, encoding="utf-8"))
    lines = [HEADER]
    for zh, en in mapping.items():
        if not isinstance(en, str) or not en.strip():
            raise SystemExit("empty English translation for: %r" % zh)
        lines.append("        m.put(%s, %s);\n" % (java_quote(zh), java_quote(en)))
    lines.append(FOOTER)
    out = "".join(lines)
    with open(DST, "w", encoding="utf-8", newline="\n") as f:
        f.write(out)
    print("wrote %s (%d entries, %d lines)" % (DST, len(mapping), out.count("\n")))


if __name__ == "__main__":
    main()
