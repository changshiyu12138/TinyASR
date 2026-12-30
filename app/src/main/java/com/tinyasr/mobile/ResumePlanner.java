// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

/**
 * Pure decision logic for resuming an interrupted model download.
 *
 * Extracted from {@link WebAssetServer} so the state machine can be unit-tested on a plain JVM
 * (see {@code tools/java-tests/ResumePlannerTest.java}) without a device or network.
 */
final class ResumePlanner {
    enum Action {
        /** No usable .part: request the whole file. */
        DOWNLOAD_FULL,
        /** Continue with Range from the given offset. */
        RESUME,
        /** The .part already has the full size: just verify it (no network). */
        VERIFY_EXISTING,
        /** The saved .part no longer matches the source (416 / size mismatch): delete and start over. */
        DISCARD_AND_RESTART,
        /** Transient server answer (429/5xx): back off and retry the same source. */
        RETRY_LATER,
        /** Non-retryable answer for this source (404/403/...): try the next source. */
        NEXT_SOURCE
    }

    static final class Decision {
        final Action action;
        /** Offset to resume from when {@link Action#RESUME}. */
        final long resumeFrom;
        Decision(Action action, long resumeFrom) {
            this.action = action;
            this.resumeFrom = resumeFrom;
        }
        @Override
        public String toString() {
            return action + (action == Action.RESUME ? "@" + resumeFrom : "");
        }
    }

    private ResumePlanner() { }

    /**
     * @param partBytes    bytes already stored in {@code <name>.part} (0 when absent)
     * @param hasEtag      whether the stored .part has an ETag to validate with If-Range
     * @param manifestSize expected total size from the verified manifest
     * @param httpCode     response code (200, 206, 416, 429, ...)
     * @param contentLength Content-Length of the response (may be -1/0 when unknown)
     */
    static Decision decide(long partBytes, boolean hasEtag, long manifestSize, int httpCode, long contentLength) {
        boolean resumeRequested = partBytes > 0 && hasEtag && partBytes < manifestSize;

        if (httpCode == 200) {
            // Server sent the whole entity (either we did not ask for a range, or If-Range failed).
            if (contentLength > 0 && contentLength != manifestSize) return new Decision(Action.NEXT_SOURCE, 0);
            return new Decision(Action.DOWNLOAD_FULL, 0);
        }
        if (httpCode == 206) {
            if (!resumeRequested) return new Decision(Action.DISCARD_AND_RESTART, 0);
            if (contentLength > 0 && partBytes + contentLength != manifestSize) {
                return new Decision(Action.DISCARD_AND_RESTART, 0);
            }
            return new Decision(Action.RESUME, partBytes);
        }
        if (httpCode == 416) {
            // Our .part is not a valid prefix of this entity (source changed or file shrank).
            return new Decision(Action.DISCARD_AND_RESTART, 0);
        }
        if (isTransient(httpCode)) return new Decision(Action.RETRY_LATER, 0);
        if (httpCode == 0) {
            // No usable .part and the caller asks whether we can skip the network entirely.
            return partBytes > 0 && partBytes == manifestSize
                    ? new Decision(Action.VERIFY_EXISTING, 0)
                    : new Decision(Action.DOWNLOAD_FULL, 0);
        }
        return new Decision(Action.NEXT_SOURCE, 0);
    }

    /** Whether the existing .part is complete enough to be verified instead of re-downloaded. */
    static boolean canVerifyInsteadOfDownload(long partBytes, long manifestSize) {
        return manifestSize > 0 && partBytes == manifestSize;
    }

    static boolean isTransient(int httpCode) {
        return httpCode == 429 || httpCode == 408 || httpCode == 500 || httpCode == 502
                || httpCode == 503 || httpCode == 504;
    }
}
