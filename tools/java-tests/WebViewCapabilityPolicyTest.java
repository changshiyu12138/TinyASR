// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
import com.tinyasr.mobile.WebViewCapabilityBridge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** v1.6.9: JVM checks for the fail-closed WebView capability policy. */
public final class WebViewCapabilityPolicyTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) passed++;
        else { failed++; System.out.println("FAIL  " + name); }
    }

    private static String[] allKeys() {
        List<String> keys = new ArrayList<>();
        keys.addAll(Arrays.asList(WebViewCapabilityBridge.required()));
        keys.addAll(Arrays.asList(WebViewCapabilityBridge.optional()));
        return keys.toArray(new String[0]);
    }

    private static String[] requiredOnly() {
        return WebViewCapabilityBridge.required();
    }

    public static void main(String[] args) {
        String[] required = WebViewCapabilityBridge.required();
        String[] optional = WebViewCapabilityBridge.optional();
        check("required list is populated", required.length >= 10);
        check("optional list has getUserMedia and SAB", optional.length == 2
                && Arrays.asList(optional).contains("mediaDevices")
                && Arrays.asList(optional).contains("sharedArrayBuffer"));

        String[] r = WebViewCapabilityBridge.evaluate(0, allKeys());
        check("all features pass", r[0].equals("false") && r[1].equals("ok")
                && r[2].isEmpty() && r[3].isEmpty());

        r = WebViewCapabilityBridge.evaluate(0, requiredOnly());
        check("missing optional features do not block", r[0].equals("false") && r[1].equals("ok")
                && r[3].contains("mediaDevices") && r[3].contains("sharedArrayBuffer"));

        boolean everyRequiredIsFatal = true;
        for (String omitted : required) {
            List<String> keys = new ArrayList<>(Arrays.asList(allKeys()));
            keys.remove(omitted);
            r = WebViewCapabilityBridge.evaluate(0, keys.toArray(new String[0]));
            if (!r[0].equals("true") || !r[1].equals("missing_features")
                    || !r[2].equals(omitted)) {
                everyRequiredIsFatal = false;
                System.out.println("  required omission not caught: " + omitted + " -> " + Arrays.toString(r));
            }
        }
        check("every required feature is individually fatal", everyRequiredIsFatal);

        r = WebViewCapabilityBridge.evaluate(1, allKeys());
        check("missing WebView provider blocks before probe", r[0].equals("true")
                && r[1].equals("provider_missing") && r[2].isEmpty());

        r = WebViewCapabilityBridge.evaluate(2, allKeys());
        check("probe timeout blocks", r[0].equals("true") && r[1].equals("timeout"));

        r = WebViewCapabilityBridge.evaluate(0, null);
        check("empty probe map fails closed as probe_error", r[0].equals("true") && r[1].equals("probe_error"));

        r = WebViewCapabilityBridge.evaluate(3, allKeys());
        check("native probe error blocks", r[0].equals("true") && r[1].equals("probe_error"));

        r = WebViewCapabilityBridge.evaluate(99, allKeys());
        check("unknown native status fails closed", r[0].equals("true") && r[1].equals("probe_error"));

        r = WebViewCapabilityBridge.evaluate(0, new String[]{"wasm", "fetch"});
        check("only supplied features count as present", r[0].equals("true")
                && r[1].equals("missing_features") && r[2].contains("wasmModule"));

        System.out.println("WebViewCapabilityPolicyTest: passed=" + passed + " failed=" + failed);
        if (failed != 0) System.exit(1);
    }
}
