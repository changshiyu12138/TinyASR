// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

import static com.tinyasr.mobile.UiText.t;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.StatFs;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * v1.6.9: imports user-selected offline model packages (raw official .gz files or a ZIP)
 * into the same private cache and with the same size + SHA-256 guarantees as network
 * downloads.
 *
 * Only names allowed by {@link AllowedModels}/{@code assets/model-manifest.json} are
 * accepted. A file is written to a temporary {@code .importing} path, verified, and only
 * then atomically renamed to its final cache name plus a {@code .verified} sidecar. The
 * importer runs on a background executor, coordinates with {@link WebAssetServer} so no
 * download/delete/clear can race it, and never logs content URIs or local paths.
 */
final class OfflineModelImporter {
    static final long SPACE_MARGIN_BYTES = 16L * 1024L * 1024L;
    static final int OUTCOME_OK = 1;
    static final int OUTCOME_SKIPPED = 2;
    static final int OUTCOME_FAILED = 3;

    interface Progress {
        /** Called from the importing thread before a model file is read. */
        void onModelStarted(String name, int index, int total);
    }

    static final class ItemResult {
        final String name;
        final int outcome;
        final String reason;

        ItemResult(String name, int outcome, String reason) {
            this.name = name == null ? "" : name;
            this.outcome = outcome;
            this.reason = reason == null ? "" : reason;
        }
    }

    static final class BatchResult {
        boolean cancelled = false;
        String batchError = "";
        long bytesWritten = 0;
        int ok = 0;
        int skipped = 0;
        int failed = 0;
        final List<ItemResult> items = new ArrayList<>();

        void add(String name, int outcome, String reason) {
            if (outcome == OUTCOME_OK) ok++;
            else if (outcome == OUTCOME_SKIPPED) skipped++;
            else failed++;
            items.add(new ItemResult(name, outcome, reason));
        }
    }

    private static final class ImportFailure extends Exception {
        ImportFailure(String message) { super(message); }
    }

    private static final class CancelledException extends Exception { }

    private static final class Source {
        final String displayName;
        final Uri uri;                    // raw model URI, or null for ZIP
        final File zipFile;               // staged ZIP, or null for raw
        final List<String> models;        // allowed model basenames, in archive order
        final Map<String, String> entryPaths; // model basename -> original ZIP entry name

        Source(String displayName, Uri uri, File zipFile, List<String> models,
               Map<String, String> entryPaths) {
            this.displayName = displayName;
            this.uri = uri;
            this.zipFile = zipFile;
            this.models = models;
            this.entryPaths = entryPaths;
        }
    }

    private final Context appContext;
    private final WebAssetServer server;
    private volatile boolean cancelRequested = false;

    OfflineModelImporter(Context context, WebAssetServer server) {
        this.appContext = context.getApplicationContext();
        this.server = server;
    }

    void cancel() {
        cancelRequested = true;
    }

    BatchResult importUris(List<Uri> uris, Progress progress) {
        BatchResult result = new BatchResult();
        if (uris == null || uris.isEmpty()) {
            result.batchError = t("未选择离线模型文件");
            return result;
        }
        int begin = server.beginImport();
        if (begin != WebAssetServer.IMPORT_OK) {
            result.batchError = beginProblem(begin);
            return result;
        }

        File stagingDir = new File(appContext.getCacheDir(), "offline_import");
        List<File> stagedZips = new ArrayList<>();
        long startedAt = android.os.SystemClock.elapsedRealtime();
        try {
            DiagLog.i("import", "offline import started; selected=" + uris.size());
            Set<String> claimed = new HashSet<>();
            List<Source> sources = new ArrayList<>();
            for (int i = 0; i < uris.size(); i++) {
                checkCancelled();
                Uri uri = uris.get(i);
                String display = displayName(uri);
                if (display.isEmpty()) display = t("未知文件");
                if (isZip(uri, display)) {
                    File zip;
                    try {
                        zip = stageZip(uri, stagingDir);
                    } catch (ImportFailure f) {
                        result.add(display, OUTCOME_FAILED, f.getMessage());
                        DiagLog.w("import", "offline zip staging failed at selection " + (i + 1));
                        continue;
                    } catch (CancelledException ce) {
                        throw ce;
                    } catch (Throwable e) {
                        result.add(display, OUTCOME_FAILED, t("无法读取所选文件"));
                        DiagLog.w("import", "offline zip read failed at selection " + (i + 1) + ": " + e);
                        continue;
                    }
                    stagedZips.add(zip);
                    Source source = inspectZip(zip, display, result);
                    if (source == null) continue;
                    boolean conflict = false;
                    for (String name : source.models) if (claimed.contains(name)) conflict = true;
                    if (conflict) {
                        result.add(display, OUTCOME_FAILED, t("离线包中的模型与已选文件重复"));
                        continue;
                    }
                    claimed.addAll(source.models);
                    sources.add(source);
                } else {
                    if (server.metaFor(display) == null) {
                        result.add(display, OUTCOME_FAILED, t("文件名不在允许的模型清单中"));
                        continue;
                    }
                    if (claimed.contains(display)) {
                        result.add(display, OUTCOME_FAILED, t("重复选择了同一模型文件"));
                        continue;
                    }
                    claimed.add(display);
                    List<String> models = new ArrayList<>();
                    models.add(display);
                    sources.add(new Source(display, uri, null, models, null));
                }
            }

            List<String> candidates = new ArrayList<>();
            for (Source s : sources) candidates.addAll(s.models);

            Set<String> alreadyCached = new HashSet<>();
            Map<String, Long> sizes = new LinkedHashMap<>();
            for (String name : candidates) {
                WebAssetServer.ModelMeta meta = server.metaFor(name);
                if (meta == null) {
                    result.add(name, OUTCOME_FAILED, t("模型清单中不存在该文件"));
                    continue;
                }
                if (server.isCachedModelValid(name)) alreadyCached.add(name);
                else sizes.put(name, meta.size);
            }

            long bytes = OfflineImportPolicy.bytesToWrite(sizes, null);
            int quotaMb = AppSettings.cacheQuotaMb(appContext);
            long current = server.totalCachedBytes();
            long projected = OfflineImportPolicy.projectedCacheBytes(current, sizes, null);
            if (!OfflineImportPolicy.fitsQuota(projected, quotaMb)) {
                result.batchError = t("将超出缓存上限，请先调高缓存限额或删除不需要的模型");
                DiagLog.w("import", "offline import refused by cache quota; current=" + current
                        + ", incoming=" + bytes + ", quotaMb=" + quotaMb);
                return result;
            }
            File modelsDir = server.getModelsDir();
            if (!modelsDir.isDirectory() && !modelsDir.mkdirs()) {
                result.batchError = t("无法创建模型缓存目录");
                return result;
            }
            long free = freeBytes(modelsDir);
            if (!OfflineImportPolicy.fitsFreeSpace(free, bytes, SPACE_MARGIN_BYTES)) {
                result.batchError = t("存储空间不足，请清理存储后重试");
                DiagLog.w("import", "offline import refused by free space; need=" + bytes
                        + " (+margin), free=" + free);
                return result;
            }

            for (String name : alreadyCached) {
                result.add(name, OUTCOME_SKIPPED, "");
                DiagLog.i("import", "offline model already cached: " + name);
            }

            int total = candidates.size();
            int[] index = {0};
            if (bytes > 0) {
                outer:
                for (Source source : sources) {
                    if (source.zipFile == null) {
                        String name = source.models.get(0);
                        index[0]++;
                        if (alreadyCached.contains(name)) continue;
                        if (progress != null) progress.onModelStarted(name, index[0], total);
                        checkCancelled();
                        importRaw(source.uri, name, result);
                    } else {
                        Set<String> handled = new HashSet<>();
                        try (ZipFile zf = new ZipFile(source.zipFile)) {
                            for (String name : source.models) {
                                index[0]++;
                                if (alreadyCached.contains(name)) continue;
                                if (progress != null) progress.onModelStarted(name, index[0], total);
                                checkCancelled();
                                WebAssetServer.ModelMeta meta = server.metaFor(name);
                                if (meta == null) {
                                    result.add(name, OUTCOME_FAILED, t("模型清单中不存在该文件"));
                                    handled.add(name);
                                    continue;
                                }
                                String entryPath = source.entryPaths == null ? null : source.entryPaths.get(name);
                                ZipEntry ze = entryPath == null ? null : zf.getEntry(entryPath);
                                if (ze == null || ze.isDirectory()) {
                                    result.add(name, OUTCOME_FAILED, t("无法读取离线包"));
                                    handled.add(name);
                                    continue;
                                }
                                try (InputStream in = zf.getInputStream(ze)) {
                                    if (in == null) throw new ImportFailure(t("无法读取离线包"));
                                    long written = copyAndVerify(in, name, meta);
                                    result.add(name, OUTCOME_OK, "");
                                    result.bytesWritten += written;
                                    handled.add(name);
                                    DiagLog.i("import", "offline model imported: " + name + " (" + written + " bytes)");
                                } catch (ImportFailure f) {
                                    result.add(name, OUTCOME_FAILED, f.getMessage());
                                    handled.add(name);
                                    DiagLog.w("import", "offline model failed: " + name + " (" + f.getMessage() + ")");
                                } catch (CancelledException ce) {
                                    throw ce;
                                } catch (Throwable e) {
                                    result.add(name, OUTCOME_FAILED, t("无法读取离线包"));
                                    handled.add(name);
                                    DiagLog.w("import", "offline model read failed: " + name + ": " + e);
                                }
                            }
                        } catch (CancelledException ce) {
                            throw ce;
                        } catch (Throwable e) {
                            DiagLog.w("import", "offline zip became unreadable: " + e);
                            for (String name : source.models) {
                                if (!alreadyCached.contains(name) && !handled.contains(name)) {
                                    result.add(name, OUTCOME_FAILED, t("无法读取离线包"));
                                }
                            }
                        }
                    }
                }
            }
        } catch (CancelledException ce) {
            result.cancelled = true;
            DiagLog.i("import", "offline import cancelled by user");
        } catch (Throwable e) {
            if (result.batchError.isEmpty()) result.batchError = t("离线导入失败，请检查文件后重试");
            DiagLog.e("import", "offline import failed unexpectedly", e);
        } finally {
            for (File f : stagedZips) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            if (stagingDir.isDirectory()) {
                File[] left = stagingDir.listFiles();
                if (left != null && left.length == 0) {
                    //noinspection ResultOfMethodCallIgnored
                    stagingDir.delete();
                }
            }
            server.endImport();
            long ms = Math.max(0, android.os.SystemClock.elapsedRealtime() - startedAt);
            DiagLog.i("import", "offline import finished; ok=" + result.ok + ", skipped=" + result.skipped
                    + ", failed=" + result.failed + ", cancelled=" + result.cancelled
                    + ", bytes=" + result.bytesWritten + ", ms=" + ms);
        }
        return result;
    }

    private String beginProblem(int begin) {
        if (begin == WebAssetServer.IMPORT_BUSY_DOWNLOAD) {
            return t("有模型正在下载，请先等待完成或取消下载，再导入离线模型");
        }
        if (begin == WebAssetServer.IMPORT_BUSY_CLEARING) return t("模型缓存正在清理，请稍后重试");
        if (begin == WebAssetServer.IMPORT_BUSY_IMPORT) return t("正在导入离线模型，请稍候");
        return t("无法开始导入离线模型");
    }

    private Source inspectZip(File zip, String display, BatchResult result) {
        Set<String> allowed = server.allowedModelNames();
        try (ZipFile zf = new ZipFile(zip)) {
            List<OfflineImportPolicy.ArchiveEntry> entries = new ArrayList<>();
            Map<String, String> entryPaths = new HashMap<>();
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                OfflineImportPolicy.ArchiveEntry e =
                        OfflineImportPolicy.classifyArchiveEntry(ze.getName(), allowed);
                if (e.kind == OfflineImportPolicy.ENTRY_INVALID) {
                    String msg = OfflineImportPolicy.ERROR_PATH.equals(e.error)
                            ? t("离线包包含不安全的路径") : t("离线包包含未在模型清单中的文件");
                    result.add(display, OUTCOME_FAILED, msg);
                    return null;
                }
                if (e.kind == OfflineImportPolicy.ENTRY_MODEL && !ze.isDirectory()) {
                    entries.add(e);
                    entryPaths.put(e.name, ze.getName());
                }
            }
            if (entries.isEmpty()) {
                result.add(display, OUTCOME_FAILED, t("离线包中没有可导入的模型文件"));
                return null;
            }
            if (!OfflineImportPolicy.hasConsistentFolderLayout(entries)) {
                result.add(display, OUTCOME_FAILED, t("离线包必须将模型放在根目录或同一个文件夹内"));
                return null;
            }
            if (!OfflineImportPolicy.duplicateNames(entries).isEmpty()) {
                result.add(display, OUTCOME_FAILED, t("离线包包含重复的模型文件"));
                return null;
            }
            List<String> names = new ArrayList<>();
            for (OfflineImportPolicy.ArchiveEntry e : OfflineImportPolicy.modelEntries(entries)) {
                if (server.metaFor(e.name) == null) {
                    result.add(display, OUTCOME_FAILED, t("模型清单中不存在该文件"));
                    return null;
                }
                names.add(e.name);
            }
            return new Source(display, null, zip, names, entryPaths);
        } catch (IOException e) {
            DiagLog.w("import", "cannot inspect offline zip: " + e);
            String detail = String.valueOf(e.getMessage()).toLowerCase(Locale.US);
            String msg = detail.contains("invalid zip entry path") || detail.contains("..")
                    ? t("离线包包含不安全的路径") : t("无法读取离线包");
            result.add(display, OUTCOME_FAILED, msg);
            return null;
        }
    }

    private File stageZip(Uri uri, File stagingDir) throws ImportFailure, CancelledException {
        if (!stagingDir.isDirectory() && !stagingDir.mkdirs()) {
            throw new ImportFailure(t("无法创建临时目录"));
        }
        File modelsDir = server.getModelsDir();
        if (!modelsDir.exists()) modelsDir.mkdirs();
        long maxZip = server.totalManifestBytes() + 64L * 1024L * 1024L;
        long declared = declaredSize(uri);
        if (declared > maxZip) throw new ImportFailure(t("离线包过大"));
        if (declared > 0 && freeBytes(modelsDir) < declared + SPACE_MARGIN_BYTES) {
            throw new ImportFailure(t("存储空间不足，请清理存储后重试"));
        }
        File tmp = null;
        boolean ok = false;
        try {
            tmp = File.createTempFile("bundle-", ".zip", stagingDir);
            try (InputStream in = openRead(uri); FileOutputStream out = new FileOutputStream(tmp)) {
                if (in == null) throw new IOException("content provider returned no stream");
                byte[] buf = new byte[64 * 1024];
                long total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    checkCancelled();
                    total += n;
                    if (total > maxZip) throw new ImportFailure(t("离线包过大"));
                    out.write(buf, 0, n);
                }
                out.flush();
            }
            ok = true;
            return tmp;
        } catch (ImportFailure | CancelledException e) {
            throw e;
        } catch (Throwable e) {
            DiagLog.w("import", "cannot stage offline zip: " + e);
            throw new ImportFailure(t("无法读取所选文件"));
        } finally {
            if (!ok && tmp != null) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
    }

    private void importRaw(Uri uri, String name, BatchResult result) throws CancelledException {
        WebAssetServer.ModelMeta meta = server.metaFor(name);
        if (meta == null) {
            result.add(name, OUTCOME_FAILED, t("模型清单中不存在该文件"));
            return;
        }
        try (InputStream in = openRead(uri)) {
            if (in == null) throw new ImportFailure(t("无法读取所选文件"));
            long written = copyAndVerify(in, name, meta);
            result.add(name, OUTCOME_OK, "");
            result.bytesWritten += written;
            DiagLog.i("import", "offline model imported: " + name + " (" + written + " bytes)");
        } catch (ImportFailure f) {
            result.add(name, OUTCOME_FAILED, f.getMessage());
            DiagLog.w("import", "offline model failed: " + name + " (" + f.getMessage() + ")");
        } catch (CancelledException ce) {
            throw ce;
        } catch (Throwable e) {
            result.add(name, OUTCOME_FAILED, t("无法读取所选文件"));
            DiagLog.w("import", "offline model read failed: " + name + ": " + e);
        }
    }

    private long copyAndVerify(InputStream in, String name, WebAssetServer.ModelMeta meta)
            throws ImportFailure, CancelledException {
        File modelsDir = server.getModelsDir();
        if (!modelsDir.isDirectory() && !modelsDir.mkdirs()) {
            throw new ImportFailure(t("无法创建模型缓存目录"));
        }
        File tmp = new File(modelsDir, name + ".importing");
        File dest = new File(modelsDir, name);
        //noinspection ResultOfMethodCallIgnored
        if (tmp.exists()) tmp.delete();
        boolean stored = false;
        String digest = "";
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] buf = new byte[64 * 1024];
                long got = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    checkCancelled();
                    got += n;
                    if (got > meta.size) throw new ImportFailure(t("文件大小与清单不一致"));
                    md.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
                out.flush();
                if (got != meta.size) throw new ImportFailure(t("文件大小与清单不一致"));
                digest = toHex(md.digest());
            }
            if (!digest.equalsIgnoreCase(meta.sha256)) {
                throw new ImportFailure(t("SHA-256 校验失败"));
            }
            checkCancelled();
            if (dest.exists() && !dest.delete()) throw new ImportFailure(t("无法写入模型缓存"));
            if (!tmp.renameTo(dest)) throw new ImportFailure(t("无法写入模型缓存"));
            stored = true;
            server.markModelVerified(name, digest);
            //noinspection ResultOfMethodCallIgnored
            new File(modelsDir, name + ".part").delete();
            //noinspection ResultOfMethodCallIgnored
            new File(modelsDir, name + ".part.etag").delete();
            return meta.size;
        } catch (ImportFailure | CancelledException e) {
            throw e;
        } catch (Throwable e) {
            DiagLog.w("import", "cannot store imported model " + name + ": " + e);
            throw new ImportFailure(t("无法写入模型缓存"));
        } finally {
            if (!stored) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
    }

    private InputStream openRead(Uri uri) throws IOException {
        ContentResolver cr = appContext.getContentResolver();
        return cr.openInputStream(uri);
    }

    private String displayName(Uri uri) {
        if (uri == null) return "";
        String name = null;
        try (Cursor c = appContext.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = c.getString(idx);
            }
        } catch (Throwable ignored) { }
        if (name == null || name.isEmpty()) {
            String last = uri.getLastPathSegment();
            if (last != null) {
                int slash = Math.max(last.lastIndexOf('/'), last.lastIndexOf('\\'));
                name = slash >= 0 ? last.substring(slash + 1) : last;
            }
        }
        return name == null ? "" : name;
    }

    private long declaredSize(Uri uri) {
        try (Cursor c = appContext.getContentResolver().query(uri,
                new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) return Math.max(0, c.getLong(idx));
            }
        } catch (Throwable ignored) { }
        return -1;
    }

    private boolean isZip(Uri uri, String displayName) {
        if (displayName != null && displayName.toLowerCase(Locale.US).endsWith(".zip")) return true;
        try {
            String mime = appContext.getContentResolver().getType(uri);
            if (mime == null) return false;
            String m = mime.toLowerCase(Locale.US);
            // Do not use contains("zip"): "application/gzip" (the normal .gz type) also contains it.
            return "application/zip".equals(m) || "application/x-zip".equals(m)
                    || "application/x-zip-compressed".equals(m);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private long freeBytes(File dir) {
        try {
            return new StatFs(dir.getAbsolutePath()).getAvailableBytes();
        } catch (Throwable t) {
            return Long.MAX_VALUE;
        }
    }

    private void checkCancelled() throws CancelledException {
        if (cancelRequested || Thread.currentThread().isInterrupted()) throw new CancelledException();
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b & 0xff));
        return sb.toString();
    }
}
