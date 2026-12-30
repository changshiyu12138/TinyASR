// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

/** Bridge for the plain-JVM UiTextTest (UiText itself is pure Java, package-private). */
public final class UiTextBridge {
    private UiTextBridge() { }

    public static String resolve(String pref, String systemLanguage) {
        return UiText.resolve(pref, systemLanguage);
    }

    public static String translate(String language, String text) {
        return UiText.translate(language, text);
    }

    public static void setLanguage(String language) {
        UiText.setLanguage(language);
    }

    public static String t(String text) {
        return UiText.t(text);
    }

    public static String language() {
        return UiText.language();
    }
}
