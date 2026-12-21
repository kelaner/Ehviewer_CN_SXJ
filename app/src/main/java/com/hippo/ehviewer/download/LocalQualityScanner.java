package com.hippo.ehviewer.download;

import android.os.Handler;
import android.os.Looper;
import android.content.Context;
import androidx.annotation.NonNull;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.client.EhRequest;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.data.GalleryDetail;
import com.hippo.ehviewer.spider.SpiderDen;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.spider.SpiderQueen;
import com.hippo.ehviewer.gallery.GalleryProvider2;
import com.hippo.unifile.UniFile;
import java.util.List;
import java.util.ArrayList;

/** Local-only quality detection and repair for interrupted original upgrades. */
public final class LocalQualityScanner {
    public interface Callback { void onComplete(int originals, int nonOriginal, int unknown, int repaired, List<String> issues); }
    public interface Progress {
        void onProgress(int done, int total);
        default boolean isCancelled() { return false; }
    }
    private LocalQualityScanner() { }
    public static void scan(@NonNull Context context, @NonNull List<DownloadInfo> items, @NonNull DownloadManager manager,
            @NonNull Progress progress, @NonNull Callback callback) {
        new Thread(() -> {
            int original = 0, nonOriginal = 0, unknown = 0, repaired = 0;
            List<String> issues = new ArrayList<>();
            int done = 0;
            for (DownloadInfo info : items) {
                if (Thread.currentThread().isInterrupted() || progress.isCancelled()) break;
                int state = manager.getDownloadState(info.gid);
                if (state == DownloadInfo.STATE_DOWNLOAD || state == DownloadInfo.STATE_WAIT) continue;
                List<String> found = inspectFiles(info);
                if (!found.isEmpty()) {
                    String gallery = info.title == null || info.title.trim().isEmpty()
                            ? Long.toString(info.gid) : info.title + " (" + info.gid + ")";
                    for (String issue : found) issues.add(gallery + " · " + issue);
                }
                SpiderInfo.Quality quality = detect(context, info);
                info.downloadQuality = quality;
                if (quality == SpiderInfo.Quality.ORIGINAL) {
                    original++;
                    if (info.state != DownloadInfo.STATE_FINISH && SpiderQueen.isUpgrading(info.gid)) {
                        new Handler(Looper.getMainLooper()).post(() -> manager.restoreCompletedDownload(info.gid));
                        repaired++;
                    }
                } else if (quality == SpiderInfo.Quality.UNKNOWN) unknown++; else nonOriginal++;
                int completed = ++done;
                new Handler(Looper.getMainLooper()).post(() -> progress.onProgress(completed, items.size()));
            }
            int a = original, b = nonOriginal, c = unknown, d = repaired;
            new Handler(Looper.getMainLooper()).post(() -> callback.onComplete(a, b, c, d, issues));
        }, "LocalQualityScanner").start();
    }
    public static boolean isDefinitelyOriginal(@NonNull DownloadInfo info) {
        try {
            SpiderInfo header = SpiderInfo.getSpiderInfo(info);
            if (header != null && header.hasStandardPages()) return false;
            if (info.downloadQuality != null && info.downloadQuality != SpiderInfo.Quality.UNKNOWN
                    && info.downloadQuality != SpiderInfo.Quality.ORIGINAL) return false;
            if (info.downloadQuality == SpiderInfo.Quality.ORIGINAL
                    || DownloadSizeCheck.isOriginalRatio(info.downloadSizeRatio)) return true;
            return header != null && header.getQuality() == SpiderInfo.Quality.ORIGINAL;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
    public static void loadMissingReferences(Context context, @NonNull List<DownloadInfo> items,
            @NonNull DownloadManager manager, @NonNull Callback callback) {
        new Thread(() -> {
            int completed = 0;
            for (DownloadInfo info : items) {
                if (Thread.currentThread().isInterrupted()) break;
                GalleryDetail cached = EhApplication.getGalleryDetailCache(context).get(info.gid);
                if (info.state == DownloadInfo.STATE_DOWNLOAD || info.state == DownloadInfo.STATE_WAIT) continue;
                if (cached != null && cached.size != null) {
                    EhDB.updateDownloadMetadata(info, cached);
                    info.downloadQuality = detect(context, info);
                    if (info.downloadQuality == SpiderInfo.Quality.ORIGINAL && info.state != DownloadInfo.STATE_FINISH
                            && SpiderQueen.isUpgrading(info.gid)) manager.restoreCompletedDownload(info.gid);
                    completed++;
                    continue;
                }
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                String url = com.hippo.ehviewer.client.EhUrl.getGalleryDetailUrl(info.gid, info.token);
                EhApplication.getEhClient(context).execute(new EhRequest().setMethod(EhClient.METHOD_GET_GALLERY_DETAIL)
                        .setArgs(url).setCallback(new EhClient.Callback<GalleryDetail>() {
                            @Override public void onSuccess(GalleryDetail result) {
                                EhApplication.getGalleryDetailCache(context).put(result.gid, result);
                                try {
                                    EhDB.updateDownloadMetadata(info, result);
                                    info.downloadQuality = detect(context, info);
                                    if (info.downloadQuality == SpiderInfo.Quality.ORIGINAL && info.state != DownloadInfo.STATE_FINISH
                                            && SpiderQueen.isUpgrading(info.gid)) manager.restoreCompletedDownload(info.gid);
                                } catch (RuntimeException ignored) { }
                                latch.countDown();
                            }
                            @Override public void onFailure(Exception e) { latch.countDown(); }
                            @Override public void onCancel() { latch.countDown(); }
                        }));
                try { latch.await(45, java.util.concurrent.TimeUnit.SECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
                completed++;
            }
            int count = completed;
            new Handler(Looper.getMainLooper()).post(() -> callback.onComplete(0, 0, items.size() - count, 0, java.util.Collections.emptyList()));
        }, "LocalQualityReferences").start();
    }
    private static SpiderInfo.Quality detect(Context context, DownloadInfo info) {
        if (info.archiveUri != null && !info.archiveUri.isEmpty()) return SpiderInfo.Quality.UNKNOWN;
        try {
            SpiderInfo header = SpiderInfo.getSpiderInfo(info);
            boolean headerOriginal = false;
            if (header != null) {
                SpiderInfo.Quality q = header.getQuality();
                if (header.hasStandardPages() && q == SpiderInfo.Quality.UNKNOWN) return SpiderInfo.Quality.MIXED;
                if (q != SpiderInfo.Quality.UNKNOWN && q != SpiderInfo.Quality.ORIGINAL) return q;
                headerOriginal = q == SpiderInfo.Quality.ORIGINAL;
            }
            if (!inspectFiles(info).isEmpty()) return SpiderInfo.Quality.UNKNOWN;
            if (headerOriginal) return SpiderInfo.Quality.ORIGINAL;
            GalleryDetail detail = EhApplication.getGalleryDetailCache(context).get(info.gid);
            String expectedSize = detail != null && detail.size != null ? detail.size : info.downloadExpectedSize;
            if (info.pages <= 0 || expectedSize == null) return SpiderInfo.Quality.UNKNOWN;
            double ratio = DownloadSizeCheck.ratio(SpiderDen.getGalleryDownloadDir(info), info.pages, expectedSize);
            info.downloadSizeRatio = ratio;
            info.downloadExpectedSize = expectedSize;
            EhDB.saveDownloadQualityMetadata(info);
            if (detail != null) {
                detail.downloadSizeRatio = ratio;
                detail.downloadExpectedSize = expectedSize;
                EhDB.updateDownloadMetadata(info, detail);
            }
            switch (DownloadSizeCheck.classify(ratio)) {
                case ORIGINAL: return SpiderInfo.Quality.ORIGINAL;
                case SMALLER: return SpiderInfo.Quality.STANDARD;
                default: return SpiderInfo.Quality.UNKNOWN;
            }
        } catch (RuntimeException ignored) { return SpiderInfo.Quality.UNKNOWN; }
    }

    static List<String> inspectFiles(DownloadInfo info) {
        List<String> issues = new ArrayList<>();
        UniFile dir = SpiderDen.getExistingGalleryDownloadDir(info);
        if (dir == null) return java.util.Collections.singletonList("下载目录不存在");
        if (info.pages <= 0) return java.util.Collections.singletonList("页数未知");
        UniFile[] files = dir.listFiles();
        if (files == null) return java.util.Collections.singletonList("目录不可读取");
        int[] count = new int[info.pages];
        for (UniFile file : files) {
            String name = file.getName();
            if (name == null) { issues.add("存在无法读取名称的文件"); continue; }
            if (name.startsWith(".upgrade-") || name.startsWith(".backup-")) {
                issues.add("保护性文件：" + name);
                continue;
            }
            boolean image = false;
            int page = -1;
            if (name.matches("[0-9]{8}\\.(?i:jpg|jpeg|png|gif|webp)")) {
                page = Integer.parseInt(name.substring(0, 8));
                image = true;
            }
            if (!image) continue;
            if (page < 1 || page > info.pages) { issues.add("越界页文件：" + name); continue; }
            if (!file.isFile()) { issues.add("页文件类型异常：" + name); continue; }
            count[page - 1]++;
            if (file.length() <= 0) issues.add("零字节文件：" + name);
        }
        for (int i = 0; i < count.length; i++) {
            if (count[i] == 0) issues.add(String.format(java.util.Locale.ROOT, "缺页 %08d", i + 1));
            else if (count[i] > 1) issues.add(String.format(java.util.Locale.ROOT, "第 %08d 页存在 %d 种格式重复", i + 1, count[i]));
        }
        return issues;
    }
}
