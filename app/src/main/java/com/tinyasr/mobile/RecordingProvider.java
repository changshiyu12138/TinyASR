// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/**
 * Minimal read-only file {@link ContentProvider} used to share recordings and subtitle files — a
 * dependency-free equivalent of androidx FileProvider (this project builds without Gradle/AndroidX).
 *
 * Authority: {@code <applicationId>.files}.
 * URIs:
 *   - {@code content://<authority>/recordings/<file>} for regular files directly inside {@code files/recordings/}
 *   - {@code content://<authority>/subtitles/<file>} for temporary subtitle files inside {@code cache/subtitles/}
 *   - {@code content://<authority>/diagnostics/<file>} for a diagnostic ZIP in {@code cache/diagnostics/} (v1.6.3)
 *
 * Only regular files directly inside the mapped directory are served; path traversal is rejected.
 * The provider is not exported; grants are per-URI through the share intent.
 */
public class RecordingProvider extends ContentProvider {
    static final String AUTHORITY_SUFFIX = ".files";
    static final String PATH = "recordings";
    static final String PATH_SUBTITLES = "subtitles";
    static final String PATH_DIAGNOSTICS = "diagnostics";

    static String authority(Context ctx) {
        return ctx.getPackageName() + AUTHORITY_SUFFIX;
    }

    /** Content URI for a file that lives in the recordings directory. */
    static Uri uriFor(Context ctx, File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(authority(ctx))
                .appendPath(PATH)
                .appendPath(file.getName())
                .build();
    }

    /** Content URI for a temporary subtitle file in {@code cache/subtitles/}. */
    static Uri subtitleUriFor(Context ctx, File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(authority(ctx))
                .appendPath(PATH_SUBTITLES)
                .appendPath(file.getName())
                .build();
    }

    /** Ensures the private cache directory used for shared subtitle files exists. */
    static File subtitleDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), PATH_SUBTITLES);
        if (!dir.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    /** Content URI for a temporary diagnostic ZIP in {@code cache/diagnostics/} (v1.6.3). */
    static Uri diagnosticUriFor(Context ctx, File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(authority(ctx))
                .appendPath(PATH_DIAGNOSTICS)
                .appendPath(file.getName())
                .build();
    }

    /** Ensures the private cache directory used for shared diagnostic bundles exists. */
    static File diagnosticDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), PATH_DIAGNOSTICS);
        if (!dir.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null) return "application/octet-stream";
        if (name.endsWith(".txt")) return "text/plain";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".srt")) return "application/x-subrip";
        if (name.endsWith(".vtt")) return "text/vtt";
        if (name.endsWith(".zip")) return "application/zip";
        return "audio/wav";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        final File file;
        try {
            file = resolve(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = file.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = file.length();
            else row[i] = null;
        }
        cursor.addRow(row);
        return cursor;
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        List<String> segments = uri.getPathSegments();
        if (segments == null || segments.size() < 2) {
            throw new FileNotFoundException("invalid provider path");
        }
        String kind = segments.get(0);
        String name = segments.get(1);
        if (segments.size() != 2 || name == null || name.isEmpty()
                || name.contains("..") || name.contains("/") || name.contains("\\")) {
            throw new FileNotFoundException("invalid file name");
        }
        Context ctx = getContext();
        if (ctx == null) throw new FileNotFoundException("no context");
        File dir;
        if (PATH.equals(kind)) {
            dir = new File(ctx.getFilesDir(), RecordingStore.DIR);
        } else if (PATH_SUBTITLES.equals(kind)) {
            dir = subtitleDir(ctx);
        } else if (PATH_DIAGNOSTICS.equals(kind)) {
            dir = diagnosticDir(ctx);
        } else {
            throw new FileNotFoundException("unknown provider path: " + kind);
        }
        File file = new File(dir, name);
        try {
            String base = dir.getCanonicalPath() + File.separator;
            if (!file.getCanonicalPath().startsWith(base)) {
                throw new FileNotFoundException("outside provider directory");
            }
        } catch (java.io.IOException e) {
            throw new FileNotFoundException("cannot resolve file path");
        }
        if (!file.isFile()) throw new FileNotFoundException("no such file: " + name);
        return file;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only provider");
    }
}
