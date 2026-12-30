// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.LinkedHashMap;
import java.util.Map;

/** v1.6.9: plain-JVM bridge for WebViewCapabilityPolicy. */
public final class WebViewCapabilityBridge {
    private WebViewCapabilityBridge() { }

    /**
     * @param status nativeStatus constant (0 ok, 1 provider missing, 2 timeout, 3 probe error)
     * @param enabledKeys feature keys set true; pass null for an empty probe result
     * @returns {blocked, reason, missingRequiredCsv, missingOptionalCsv}
     */
    public static String[] evaluate(int status, String[] enabledKeys) {
        if (enabledKeys == null) {
            WebViewCapabilityPolicy.Result r = WebViewCapabilityPolicy.evaluate(status, null);
            return new String[]{String.valueOf(r.blocked), r.reason,
                    String.join(",", r.missingRequired), String.join(",", r.missingOptional)};
        }
        Map<String, Boolean> features = new LinkedHashMap<>();
        for (String k : WebViewCapabilityPolicy.REQUIRED_FEATURES) features.put(k, false);
        for (String k : WebViewCapabilityPolicy.OPTIONAL_FEATURES) features.put(k, false);
        if (enabledKeys != null) {
            for (String k : enabledKeys) {
                if (k != null) features.put(k, true);
            }
        }
        WebViewCapabilityPolicy.Result r = WebViewCapabilityPolicy.evaluate(status, features);
        return new String[]{String.valueOf(r.blocked), r.reason,
                String.join(",", r.missingRequired), String.join(",", r.missingOptional)};
    }

    public static String[] required() {
        return WebViewCapabilityPolicy.REQUIRED_FEATURES.clone();
    }

    public static String[] optional() {
        return WebViewCapabilityPolicy.OPTIONAL_FEATURES.clone();
    }
}
