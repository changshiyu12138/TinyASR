// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import static com.tinyasr.mobile.UiText.t;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Recording file library: WAV files plus a small JSON sidecar (name, language, duration, transcript,
 * and since v1.4.1 the timed transcript segments used for subtitles).
 *
 * Since v1.5.0 the sidecar is schema 2 and stores up to {@link #MAX_REVISIONS} transcript revisions
 * ({@code revisions} array + {@code current} index). The top-level {@code transcript}/{@code segments}
 * fields always mirror the current revision, so v1.4.x readers and the .txt export keep working.
 * A legacy sidecar (no {@code revisions} array) is presented as one revision and converted when a
 * revision operation writes the file.
 *
 * Files live in the app private directory {@code files/recordings/} by default (no storage permission).
 * "Export" copies a recording into the shared Music/TinyASR folder via MediaStore on Android 10+,
 * and "share" hands out a content URI through RecordingProvider (declared in AndroidManifest.xml).
 * "Delete" removes the WAV, its JSON metadata and any cached transcript .txt sidecar.
 */
final class RecordingStore {
    static final String DIR = "recordings";
    /** Maximum number of transcript revisions kept per recording (oldest revisions are dropped). */
    static final int MAX_REVISIONS = 10;
    static final int MAX_TRANSCRIPT_CHARS = 200_000;
    static final int MAX_SEGMENTS = 4000;
    private static final long MAX_META_BYTES = 12L * 1024 * 1024;

    /** One transcript revision of a recording (schema 2). */
    static final class Revision {
        final String id;
        final long createdAt;
        final String source;
        final String lang;
        final String transcript;
        final String segmentsJson;
        final int charCount;
        final int segmentCount;

        Revision(String id, long createdAt, String source, String lang, String transcript, String segmentsJson) {
            this.id = id;
            this.createdAt = createdAt;
            this.source = source == null ? "" : source;
            this.lang = lang == null ? "" : lang;
            this.transcript = transcript;
            this.segmentsJson = segmentsJson;
            this.charCount = transcript == null ? 0 : transcript.length();
            this.segmentCount = countSegments(segmentsJson);
        }

        boolean hasTranscript() {
            return transcript != null && !transcript.isEmpty();
        }

        boolean hasTimeline() {
            return segmentsJson != null && !segmentsJson.isEmpty();
        }
    }

    static final class Recording {
        final File wav;
        final String displayName;
        final int durationSec;
        final long createdAt;
        final String lang;
        final boolean hasTranscript;
        /** JSON array of {startMs,endMs,text} for the recording's current transcript, or null. */
        final String segmentsJson;
        final boolean hasTimeline;
        /** All transcript revisions, oldest first. Empty for a recording without any transcript. */
        final List<Revision> revisions;
        /** Index into {@link #revisions}, or -1 when there are no revisions. */
        final int currentRevision;

        Recording(File wav, String displayName, int durationSec, long createdAt, String lang,
                  boolean hasTranscript, String segmentsJson, List<Revision> revisions, int currentRevision) {
            this.wav = wav;
            this.displayName = displayName;
            this.durationSec = durationSec;
            this.createdAt = createdAt;
            this.lang = lang;
            this.hasTranscript = hasTranscript;
            this.segmentsJson = segmentsJson;
            this.hasTimeline = segmentsJson != null && !segmentsJson.isEmpty();
            this.revisions = revisions;
            this.currentRevision = currentRevision;
        }

        String sizeLabel() {
            return RecordingNaming.formatSize(wav.length());
        }
    }

    private final Context ctx;
    private final File dir;

    RecordingStore(Context context) {
        this.ctx = context.getApplicationContext();
        this.dir = new File(ctx.getFilesDir(), DIR);
        if (!dir.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
    }

    File dir() {
        return dir;
    }

    /** All recordings, newest first. Files without metadata still show up (name/duration from the file name). */
    List<Recording> list() {
        List<Recording> out = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files == null) return out;
        for (File f : files) {
            if (!f.isFile() || !RecordingNaming.isRecordingFile(f.getName())) continue;
            String meta = readMeta(f);
            String displayName = null;
            String lang = "";
            int dur = RecordingNaming.parseDurationSeconds(f.getName());
            String transcript = null;
            String segmentsJson = null;
            List<Revision> revisions = new ArrayList<>();
            int current = -1;
            if (meta != null) {
                try {
                    JSONObject o = new JSONObject(meta);
                    displayName = o.optString("name", null);
                    lang = o.optString("lang", "");
                    dur = o.optInt("durationSec", dur);
                    transcript = cleanTranscript(o.optString("transcript", null));
                    JSONArray topSegs = sanitizeSegments(o.optJSONArray("segments"));
                    if (topSegs != null) segmentsJson = topSegs.toString();
                    revisions = parseRevisions(o, f);
                    if (!revisions.isEmpty()) {
                        JSONArray arr = o.optJSONArray("revisions");
                        if (arr != null) {
                            current = clamp(o.optInt("current", revisions.size() - 1), 0, revisions.size() - 1);
                        } else {
                            current = 0;
                        }
                        if (transcript == null && segmentsJson == null) {
                            Revision cur = revisions.get(current);
                            transcript = cur.transcript;
                            segmentsJson = cur.segmentsJson;
                        }
                    }
                } catch (Throwable ignored) { }
            }
            if (displayName == null || displayName.trim().isEmpty()) {
                displayName = stripExtension(f.getName());
            }
            out.add(new Recording(f, displayName, Math.max(0, dur), f.lastModified(), lang,
                    transcript != null && !transcript.isEmpty(), segmentsJson,
                    Collections.unmodifiableList(new ArrayList<>(revisions)), current));
        }
        Collections.sort(out, (a, b) -> Long.compare(b.createdAt, a.createdAt));
        return out;
    }

    /** Creates the target WAV file name for a new recording (guaranteed unique). */
    File newFile(long epochMillis, String lang, int durationSec) {
        String base = RecordingNaming.buildFileName(epochMillis, lang, durationSec);
        File f = new File(dir, base);
        int i = 1;
        while (f.exists()) {
            String name = base.substring(0, base.length() - RecordingNaming.EXT.length());
            f = new File(dir, name + "-" + i + RecordingNaming.EXT);
            i++;
        }
        return f;
    }

    /** Writes the sidecar metadata for a saved recording (segmentsJson may be null/empty). */
    void writeMeta(File wav, String displayName, String lang, int durationSec, String transcript, String segmentsJson) {
        try {
            long now = System.currentTimeMillis();
            JSONObject o = new JSONObject();
            o.put("schema", 2);
            o.put("name", RecordingNaming.sanitizeDisplayName(displayName));
            o.put("lang", lang == null ? "" : lang);
            o.put("durationSec", Math.max(0, durationSec));
            o.put("savedAt", now);
            String tr = cleanTranscript(transcript);
            JSONArray segs = sanitizeSegments(segmentsJson);
            if (tr != null || segs != null) {
                JSONObject rev = new JSONObject();
                rev.put("id", "rev-" + now);
                rev.put("createdAt", now);
                rev.put("source", "microphone");
                rev.put("lang", lang == null ? "" : lang);
                if (tr != null) rev.put("transcript", tr);
                if (segs != null) rev.put("segments", segs);
                JSONArray arr = new JSONArray();
                arr.put(rev);
                o.put("revisions", arr);
                o.put("current", 0);
                if (tr != null) o.put("transcript", tr);
                if (segs != null) o.put("segments", segs);
            }
            writeObject(wav, o);
        } catch (Throwable t) {
            DiagLog.w("rec", "cannot write metadata for " + wav.getName() + ": " + t);
        }
    }

    /** Renames a recording's display name only; revisions, transcript and segments are preserved verbatim. */
    boolean rename(Recording r, String newName) {
        String clean = RecordingNaming.sanitizeDisplayName(newName);
        if (clean.isEmpty()) return false;
        JSONObject o = readMetaObject(r.wav);
        if (o == null) {
            try {
                o = baseMeta(r);
            } catch (Throwable t) {
                return false;
            }
        }
        try {
            o.put("name", clean);
        } catch (Throwable t) {
            return false;
        }
        // Only the name changes: do not rebuild the sidecar, or transcript revisions would be lost.
        if (!writeObject(r.wav, o)) return false;
        DiagLog.i("rec", "renamed recording " + r.wav.getName() + " -> " + clean);
        return true;
    }

    /**
     * Appends a transcript revision (migrating a legacy sidecar first), makes it current and mirrors it
     * into the top-level fields. Keeps at most {@link #MAX_REVISIONS} revisions (oldest dropped).
     */
    boolean addRevision(Recording r, String source, String lang, String transcript, String segmentsJson) {
        String tr = cleanTranscript(transcript);
        JSONArray segs = sanitizeSegments(segmentsJson);
        if (tr == null && segs == null) return false;
        try {
            JSONObject o = readMetaObject(r.wav);
            if (o == null) o = baseMeta(r);
            JSONArray arr = ensureRevisions(o, r.wav);
            long now = System.currentTimeMillis();
            JSONObject rev = new JSONObject();
            rev.put("id", nextRevisionId(arr, now));
            rev.put("createdAt", now);
            rev.put("source", source == null || source.isEmpty() ? "retranscribe" : source);
            rev.put("lang", lang == null ? "" : lang);
            if (tr != null) rev.put("transcript", tr);
            if (segs != null) rev.put("segments", segs);
            arr.put(rev);
            int dropped = 0;
            while (arr.length() > MAX_REVISIONS) {
                arr.remove(0);
                dropped++;
            }
            o.put("current", arr.length() - 1);
            mirrorCurrent(o);
            if (!writeObject(r.wav, o)) return false;
            DiagLog.i("rec", "added revision " + rev.optString("id") + " for " + r.wav.getName()
                    + " (source=" + rev.optString("source") + ", lang=" + rev.optString("lang")
                    + ", chars=" + (tr == null ? 0 : tr.length()) + ", segments=" + (segs == null ? 0 : segs.length())
                    + ", total=" + arr.length() + (dropped > 0 ? ", dropped=" + dropped : "") + ")");
            return true;
        } catch (Throwable t) {
            DiagLog.w("rec", "cannot add revision for " + r.wav.getName() + ": " + t);
            return false;
        }
    }

    /** Switches the current transcript revision and rewrites the top-level transcript/segments mirror. */
    boolean setCurrentRevision(Recording r, int index) {
        if (index < 0) return false;
        try {
            JSONObject o = readMetaObject(r.wav);
            if (o == null) return false;
            JSONArray arr = ensureRevisions(o, r.wav);
            if (index >= arr.length()) return false;
            o.put("current", index);
            mirrorCurrent(o);
            if (!writeObject(r.wav, o)) return false;
            DiagLog.i("rec", "switched revision for " + r.wav.getName() + " -> " + (index + 1) + "/" + arr.length());
            return true;
        } catch (Throwable t) {
            DiagLog.w("rec", "cannot switch revision for " + r.wav.getName() + ": " + t);
            return false;
        }
    }

    /**
     * Deletes every revision except the current one and makes it index 0.
     * Returns the number of removed revisions, 0 when there was nothing to remove, or -1 on failure.
     */
    int deleteOldRevisions(Recording r) {
        try {
            JSONObject o = readMetaObject(r.wav);
            if (o == null) return -1;
            JSONArray arr = ensureRevisions(o, r.wav);
            if (arr.length() <= 1) return 0;
            int cur = clamp(o.optInt("current", arr.length() - 1), 0, arr.length() - 1);
            JSONObject keep = arr.optJSONObject(cur);
            if (keep == null) return -1;
            JSONArray fresh = new JSONArray();
            fresh.put(keep);
            o.put("revisions", fresh);
            o.put("current", 0);
            mirrorCurrent(o);
            if (!writeObject(r.wav, o)) return -1;
            int removed = arr.length() - 1;
            DiagLog.i("rec", "deleted old revisions for " + r.wav.getName() + "; removed=" + removed + ", kept=1");
            return removed;
        } catch (Throwable t) {
            DiagLog.w("rec", "cannot delete old revisions for " + r.wav.getName() + ": " + t);
            return -1;
        }
    }

    // ------------------------------------------------------------------ metadata helpers (schema 2)

    /**
     * Parses revisions from a sidecar. A sidecar without a {@code revisions} array (legacy schema 1)
     * is presented as a single synthesized revision when it has a transcript or timeline segments.
     */
    private static List<Revision> parseRevisions(JSONObject o, File wav) {
        List<Revision> revs = new ArrayList<>();
        JSONArray arr = o.optJSONArray("revisions");
        if (arr != null) {
            long saved = o.optLong("savedAt", wav.lastModified());
            String fallbackLang = o.optString("lang", "");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject rev = arr.optJSONObject(i);
                if (rev == null) continue;
                String tr = cleanTranscript(rev.optString("transcript", null));
                JSONArray segs = sanitizeSegments(rev.optJSONArray("segments"));
                if (tr == null && segs == null) continue;
                String id = rev.optString("id", "");
                if (id.isEmpty()) id = "rev-" + i;
                String source = rev.optString("source", "microphone");
                if (source.isEmpty()) source = "microphone";
                long created = rev.optLong("createdAt", saved);
                revs.add(new Revision(id, created, source, rev.optString("lang", fallbackLang), tr,
                        segs != null ? segs.toString() : null));
            }
            if (!revs.isEmpty()) return revs;
        }
        Revision legacy = legacyRevision(o, wav);
        if (legacy != null) revs.add(legacy);
        return revs;
    }

    /** A single revision synthesized from the v1.4.x top-level transcript/segments fields. */
    private static Revision legacyRevision(JSONObject o, File wav) {
        String tr = cleanTranscript(o.optString("transcript", null));
        JSONArray segs = sanitizeSegments(o.optJSONArray("segments"));
        if (tr == null && segs == null) return null;
        long saved = o.optLong("savedAt", wav.lastModified());
        return new Revision("rev-0", saved, "microphone", o.optString("lang", ""), tr,
                segs != null ? segs.toString() : null);
    }

    /**
     * Ensures {@code o} has a {@code revisions} array (converting a legacy sidecar in memory), a valid
     * {@code current} index when non-empty, and {@code schema=2}. Returns the revisions array.
     */
    private static JSONArray ensureRevisions(JSONObject o, File wav) throws Exception {
        JSONArray arr = o.optJSONArray("revisions");
        if (arr == null) {
            arr = new JSONArray();
            Revision legacy = legacyRevision(o, wav);
            if (legacy != null) arr.put(revisionToJson(legacy));
            o.put("revisions", arr);
        }
        if (arr.length() > 0) {
            o.put("current", clamp(o.optInt("current", arr.length() - 1), 0, arr.length() - 1));
        } else {
            o.remove("current");
        }
        o.put("schema", 2);
        return arr;
    }

    private static JSONObject revisionToJson(Revision rev) throws Exception {
        JSONObject j = new JSONObject();
        j.put("id", rev.id);
        j.put("createdAt", rev.createdAt);
        j.put("source", rev.source);
        j.put("lang", rev.lang);
        if (rev.transcript != null && !rev.transcript.isEmpty()) j.put("transcript", rev.transcript);
        if (rev.segmentsJson != null && !rev.segmentsJson.isEmpty()) {
            JSONArray segs = sanitizeSegments(new JSONArray(rev.segmentsJson));
            if (segs != null) j.put("segments", segs);
        }
        return j;
    }

    /** Top-level transcript/segments always mirror the current revision (removed when that revision has none). */
    private static void mirrorCurrent(JSONObject o) throws Exception {
        o.remove("transcript");
        o.remove("segments");
        JSONArray arr = o.optJSONArray("revisions");
        if (arr == null || arr.length() == 0) {
            o.remove("current");
            return;
        }
        int cur = clamp(o.optInt("current", arr.length() - 1), 0, arr.length() - 1);
        o.put("current", cur);
        JSONObject rev = arr.optJSONObject(cur);
        if (rev == null) return;
        String tr = cleanTranscript(rev.optString("transcript", null));
        JSONArray segs = sanitizeSegments(rev.optJSONArray("segments"));
        if (tr != null) o.put("transcript", tr);
        if (segs != null) o.put("segments", segs);
    }

    private JSONObject baseMeta(Recording r) throws Exception {
        JSONObject o = new JSONObject();
        o.put("schema", 2);
        o.put("name", RecordingNaming.sanitizeDisplayName(r.displayName));
        o.put("lang", r.lang == null ? "" : r.lang);
        o.put("durationSec", Math.max(0, r.durationSec));
        o.put("savedAt", System.currentTimeMillis());
        return o;
    }

    private static String nextRevisionId(JSONArray arr, long now) {
        String base = "rev-" + now;
        String id = base;
        int n = 1;
        while (hasId(arr, id)) {
            id = base + "-" + n;
            n++;
        }
        return id;
    }

    private static boolean hasId(JSONArray arr, String id) {
        for (int i = 0; i < arr.length(); i++) {
            JSONObject rev = arr.optJSONObject(i);
            if (rev != null && id.equals(rev.optString("id", ""))) return true;
        }
        return false;
    }

    private static String cleanTranscript(String s) {
        if (s == null || s.isEmpty()) return null;
        return s.length() > MAX_TRANSCRIPT_CHARS ? s.substring(0, MAX_TRANSCRIPT_CHARS) : s;
    }

    /** Parses a segments JSON string and keeps at most {@link #MAX_SEGMENTS} object entries. */
    private static JSONArray sanitizeSegments(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            return sanitizeSegments(new JSONArray(json));
        } catch (Throwable bad) {
            DiagLog.w("rec", "ignoring invalid timeline segments: " + bad);
            return null;
        }
    }

    private static JSONArray sanitizeSegments(JSONArray segs) {
        if (segs == null || segs.length() == 0) return null;
        JSONArray out = new JSONArray();
        int n = Math.min(segs.length(), MAX_SEGMENTS);
        for (int i = 0; i < n; i++) {
            Object item = segs.opt(i);
            if (item instanceof JSONObject) out.put(item);
        }
        return out.length() == 0 ? null : out;
    }

    private static int countSegments(String segmentsJson) {
        if (segmentsJson == null || segmentsJson.isEmpty()) return 0;
        try {
            return new JSONArray(segmentsJson).length();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private JSONObject readMetaObject(File wav) {
        String meta = readMeta(wav);
        if (meta == null || meta.trim().isEmpty()) return null;
        try {
            return new JSONObject(meta);
        } catch (Throwable t) {
            DiagLog.w("rec", "cannot parse metadata for " + wav.getName() + ": " + t);
            return null;
        }
    }

    private boolean writeObject(File wav, JSONObject o) {
        File meta = new File(dir, RecordingNaming.metaName(wav.getName()));
        try (OutputStream out = new FileOutputStream(meta, false)) {
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (Throwable t) {
            DiagLog.w("rec", "cannot write metadata for " + wav.getName() + ": " + t);
            return false;
        }
    }

    private String readMeta(File wav) {
        File meta = new File(dir, RecordingNaming.metaName(wav.getName()));
        if (!meta.isFile()) return null;
        try (FileInputStream in = new FileInputStream(meta)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            int n;
            long total = 0;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > MAX_META_BYTES) {
                    DiagLog.w("rec", "metadata too large (>" + MAX_META_BYTES + " bytes) for " + wav.getName());
                    return null;
                }
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    boolean delete(Recording r) {
        File meta = new File(dir, RecordingNaming.metaName(r.wav.getName()));
        long freed = r.wav.length() + meta.length();
        File txt = new File(dir, r.wav.getName() + ".txt");
        freed += txt.length();
        boolean ok = r.wav.delete();
        //noinspection ResultOfMethodCallIgnored
        meta.delete();
        //noinspection ResultOfMethodCallIgnored
        txt.delete();
        if (ok) DiagLog.i("rec", "deleted recording " + r.wav.getName() + " (" + freed + " bytes freed)");
        return ok;
    }

    /** Deletes the oldest recordings until at most {@code keep} remain (0/negative = no limit). */
    int pruneTo(int keep) {
        if (keep <= 0) return 0;
        List<Recording> all = list();
        int removed = 0;
        for (int i = keep; i < all.size(); i++) {
            if (delete(all.get(i))) removed++;
        }
        if (removed > 0) DiagLog.i("rec", "pruned " + removed + " old recording(s); keeping newest " + keep);
        return removed;
    }

    /**
     * Copies the recording into the public Music/TinyASR folder (Android 10+ via MediaStore, no permission
     * needed) or the app-specific external dir on older versions. Returns a user-facing message.
     */
    String export(Recording r) {
        String name = RecordingNaming.sanitizeDisplayName(r.displayName);
        if (name.isEmpty()) name = stripExtension(r.wav.getName());
        String fileName = name + RecordingNaming.EXT;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "audio/wav");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/TinyASR");
                Uri uri = ctx.getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IOException("MediaStore insert returned null");
                try (OutputStream os = ctx.getContentResolver().openOutputStream(uri);
                     FileInputStream in = new FileInputStream(r.wav)) {
                    if (os == null) throw new IOException("openOutputStream returned null");
                    byte[] buf = new byte[128 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
                }
                DiagLog.i("rec", "exported " + r.wav.getName() + " to Music/TinyASR/" + fileName);
                return t("已导出到：音乐/TinyASR/") + fileName;
            }
            // Android 8-9: the public Music directory needs WRITE_EXTERNAL_STORAGE, which this app does
            // not request. Try it anyway (it may be granted by the system/user), then fall back to the
            // app-specific external Music directory, which never needs a permission.
            File music = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC);
            File target = new File(new File(music, "TinyASR"), fileName);
            try {
                copyWav(r.wav, target);
                DiagLog.i("rec", "exported " + r.wav.getName() + " to " + target.getAbsolutePath());
                return t("已导出到：") + target.getAbsolutePath();
            } catch (Throwable publicError) {
                DiagLog.w("rec", "public Music export failed (" + publicError.getMessage()
                        + "); falling back to app-specific external Music");
            }
            File fallbackDir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "TinyASR");
            File fallback = new File(fallbackDir, fileName);
            copyWav(r.wav, fallback);
            DiagLog.i("rec", "exported " + r.wav.getName() + " to app-specific " + fallback.getAbsolutePath());
            return t("已导出到应用专属目录：") + fallback.getAbsolutePath();
        } catch (Throwable t) {
            DiagLog.e("rec", "export failed for " + r.wav.getName(), t);
            return t("导出失败：") + t.getMessage();
        }
    }

    private static void copyWav(File src, File dst) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        try (OutputStream os = new FileOutputStream(dst);
             FileInputStream in = new FileInputStream(src)) {
            byte[] buf = new byte[128 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
        }
    }

    Intent shareIntent(Recording r, boolean transcript) {
        File file = r.wav;
        if (transcript) {
            File txt = transcriptFile(r);
            if (txt != null && txt.isFile()) file = txt;
        }
        Uri uri = RecordingProvider.uriFor(ctx, file);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(transcript ? "text/plain" : "audio/wav");
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.putExtra(Intent.EXTRA_SUBJECT, r.displayName);
        // ClipData lets the system share sheet show a preview and receive the URI grant.
        i.setClipData(android.content.ClipData.newRawUri(r.displayName, uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return i;
    }

    /** Writes the recording's current transcript next to it as a .txt file (returns null when there is none). */
    File transcriptFile(Recording r) {
        String meta = readMeta(r.wav);
        if (meta == null) return null;
        String transcript;
        try {
            transcript = new JSONObject(meta).optString("transcript", "");
        } catch (Throwable t) {
            return null;
        }
        if (transcript == null || transcript.isEmpty()) return null;
        File txt = new File(dir, r.wav.getName() + ".txt");
        try (OutputStream out = new FileOutputStream(txt, false)) {
            out.write(transcript.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            DiagLog.w("rec", "cannot write transcript txt: " + t);
            return null;
        }
        return txt;
    }

    long totalBytes() {
        long total = 0;
        for (Recording r : list()) total += r.wav.length();
        return total;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
