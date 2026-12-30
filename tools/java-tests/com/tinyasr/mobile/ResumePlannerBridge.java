// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

/**
 * Test-only facade for {@link ResumePlanner} (package-private) so desktop JVM tests can drive it.
 * Compiled only for tests; never packaged into the APK.
 */
public final class ResumePlannerBridge {
    private ResumePlannerBridge() { }

    /** Flattened decision: the enum is package-private, so the action is exposed by name. */
    public static final class Decision {
        public final String action;
        public final long resumeFrom;
        Decision(String action, long resumeFrom) {
            this.action = action;
            this.resumeFrom = resumeFrom;
        }
        @Override
        public String toString() {
            return action + (resumeFrom > 0 ? "@" + resumeFrom : "");
        }
    }

    public static Decision decide(long partBytes, boolean hasEtag, long manifestSize, int httpCode, long contentLength) {
        ResumePlanner.Decision d = ResumePlanner.decide(partBytes, hasEtag, manifestSize, httpCode, contentLength);
        return new Decision(d.action.name(), d.resumeFrom);
    }

    public static boolean isTransient(int httpCode) {
        return ResumePlanner.isTransient(httpCode);
    }

    public static boolean canVerifyInsteadOfDownload(long partBytes, long manifestSize) {
        return ResumePlanner.canVerifyInsteadOfDownload(partBytes, manifestSize);
    }
}
