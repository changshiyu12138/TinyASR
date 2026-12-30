// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * v1.6.9: pure-Java decision logic for the pre-start WebView capability probe.
 *
 * The actual feature detection is a tiny local page (assets/web/capability.html) evaluated
 * by the WebView. This class only turns its boolean result into a pass/block decision with
 * missing-feature lists, so all fail-closed rules are testable without a device.
 *
 * Required features mirror what the bundled demo actually uses. Optional features are
 * either backed by a native fallback (getUserMedia -> AudioRecord) or by a single-thread
 * engine path (SharedArrayBuffer/crossOriginIsolated); missing them must not block startup.
 */
final class WebViewCapabilityPolicy {
    private WebViewCapabilityPolicy() { }

    static final int NATIVE_OK = 0;
    static final int NATIVE_PROVIDER_MISSING = 1;
    static final int NATIVE_TIMEOUT = 2;
    static final int NATIVE_PROBE_ERROR = 3;

    static final String REASON_OK = "ok";
    static final String REASON_PROVIDER_MISSING = "provider_missing";
    static final String REASON_TIMEOUT = "timeout";
    static final String REASON_PROBE_ERROR = "probe_error";
    static final String REASON_MISSING_FEATURES = "missing_features";

    static final String[] REQUIRED_FEATURES = {
            "wasm", "wasmModule", "wasmInstance", "wasmMemory", "wasmValidate",
            "worker", "fetch", "response", "promise", "blob", "createObjectURL",
            "textDecoder", "audioContext", "audioWorkletNode", "audioWorkletAddModule",
            "offlineAudioContext"
    };

    static final String[] OPTIONAL_FEATURES = {
            "mediaDevices", "sharedArrayBuffer"
    };

    static final class Result {
        final boolean blocked;
        final String reason;
        final List<String> missingRequired;
        final List<String> missingOptional;

        Result(boolean blocked, String reason, List<String> missingRequired, List<String> missingOptional) {
            this.blocked = blocked;
            this.reason = reason;
            this.missingRequired = Collections.unmodifiableList(new ArrayList<>(missingRequired));
            this.missingOptional = Collections.unmodifiableList(new ArrayList<>(missingOptional));
        }
    }

    /**
     * @param nativeStatus one of NATIVE_* from the native provider check / probe lifecycle
     * @param features feature map returned by capability.html; null/empty is a probe error
     */
    static Result evaluate(int nativeStatus, Map<String, Boolean> features) {
        if (nativeStatus == NATIVE_PROVIDER_MISSING) {
            return new Result(true, REASON_PROVIDER_MISSING, Collections.emptyList(), Collections.emptyList());
        }
        if (nativeStatus == NATIVE_TIMEOUT) {
            return new Result(true, REASON_TIMEOUT, Collections.emptyList(), Collections.emptyList());
        }
        if (nativeStatus == NATIVE_PROBE_ERROR || nativeStatus != NATIVE_OK
                || features == null || features.isEmpty()) {
            return new Result(true, REASON_PROBE_ERROR, Collections.emptyList(), Collections.emptyList());
        }
        List<String> missingRequired = new ArrayList<>();
        for (String key : REQUIRED_FEATURES) {
            if (!Boolean.TRUE.equals(features.get(key))) missingRequired.add(key);
        }
        List<String> missingOptional = new ArrayList<>();
        for (String key : OPTIONAL_FEATURES) {
            if (!Boolean.TRUE.equals(features.get(key))) missingOptional.add(key);
        }
        if (!missingRequired.isEmpty()) {
            return new Result(true, REASON_MISSING_FEATURES, missingRequired, missingOptional);
        }
        return new Result(false, REASON_OK, missingRequired, missingOptional);
    }
}
