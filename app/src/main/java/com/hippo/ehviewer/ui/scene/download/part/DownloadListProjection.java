package com.hippo.ehviewer.ui.scene.download.part;

import android.content.Context;
import android.net.Uri;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.client.EhConfig;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.download.DownloadTags;
import com.hippo.ehviewer.download.DownloadSizeCheck;
import com.hippo.ehviewer.gallery.A7ZipArchive;
import com.hippo.ehviewer.spider.SpiderDen;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.spider.SpiderQueen;
import com.hippo.unifile.UniFile;
import com.hippo.unifile.UniRandomAccessFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** Current download-page conditions. Always projects a fresh manager snapshot. */
public final class DownloadListProjection {
    private enum Language {
        ALL(R.id.language_all, ""),
        CHINESE(R.id.language_chinese, GalleryInfo.S_LANG_ZH),
        JAPANESE(R.id.language_japanese, GalleryInfo.S_LANG_JA),
        ENGLISH(R.id.language_english, GalleryInfo.S_LANG_EN),
        KOREAN(R.id.language_korean, GalleryInfo.S_LANG_KO),
        DUTCH(R.id.language_dutch, GalleryInfo.S_LANG_NL),
        FRENCH(R.id.language_french, GalleryInfo.S_LANG_FR),
        GERMAN(R.id.language_german, GalleryInfo.S_LANG_DE),
        HUNGARIAN(R.id.language_hungarian, GalleryInfo.S_LANG_HU),
        ITALIAN(R.id.language_italian, GalleryInfo.S_LANG_IT),
        POLISH(R.id.language_polish, GalleryInfo.S_LANG_PL),
        PORTUGUESE(R.id.language_portuguese, GalleryInfo.S_LANG_PT),
        RUSSIAN(R.id.language_russian, GalleryInfo.S_LANG_RU),
        SPANISH(R.id.language_spanish, GalleryInfo.S_LANG_ES),
        THAI(R.id.language_thai, GalleryInfo.S_LANG_TH),
        VIETNAMESE(R.id.language_vietnamese, GalleryInfo.S_LANG_VI),
        OTHER(R.id.language_other, ""),
        UNKNOWN(R.id.language_unknown, "");

        final int id;
        final String code;

        Language(int id, String code) {
            this.id = id;
            this.code = code;
        }

        private static final Language[] OPTIONS = values();

        static Language parse(String value) {
            if (value == null || value.trim().isEmpty()) return UNKNOWN;
            String name = value.trim();
            for (Language option : OPTIONS) {
                if (!option.code.isEmpty() && (option.code.equalsIgnoreCase(name)
                        || option.name().equalsIgnoreCase(name))) return option;
            }
            if ("translated".equalsIgnoreCase(name) || "rewrite".equalsIgnoreCase(name)
                    || "unknown".equalsIgnoreCase(name) || "n/a".equalsIgnoreCase(name)) return UNKNOWN;
            return OTHER;
        }

        static Language from(Context context, DownloadInfo info) {
            Language result = parse(info.simpleLanguage);
            if (result != UNKNOWN) return result;
            if (info.simpleTags != null) {
                for (String tag : info.simpleTags) {
                    if (tag == null || !tag.startsWith("language:")) continue;
                    result = parse(tag.substring("language:".length()));
                    if (result != UNKNOWN) return result;
                }
            }
            if (context != null) {
                for (DownloadTags.Tag tag : DownloadTags.getRawTags(info.gid)) {
                    if (!"language".equals(tag.namespace)) continue;
                    result = parse(tag.raw);
                    if (result != UNKNOWN) return result;
                }
            }
            return UNKNOWN;
        }
    }

    private Language language = Language.ALL;
    public boolean hasLanguageFilter() { return language != Language.ALL; }
    public int languageId() { return language.id; }

    public enum Quality {
        ALL(R.id.quality_all, R.string.download_status_all),
        ORIGINAL(R.id.quality_original, R.string.download_quality_original),
        LIKELY_ORIGINAL(R.id.quality_likely_original, R.string.download_quality_likely_original),
        STANDARD(R.id.quality_standard, R.string.download_quality_standard),
        MIXED(R.id.quality_mixed, R.string.download_quality_mixed),
        MISMATCH(R.id.quality_mismatch, R.string.download_quality_size_mismatch),
        UNKNOWN(R.id.quality_unknown, R.string.download_quality_unknown);

        public final int id, label;

        Quality(int id, int label) {
            this.id = id;
            this.label = label;
        }

        public static Quality from(DownloadInfo info, SpiderInfo.Quality fallback) {
            if (info.archiveUri != null && !info.archiveUri.isEmpty()) return UNKNOWN;
            SpiderInfo.Quality source = info.downloadQuality != null ? info.downloadQuality : fallback;
            if (source == SpiderInfo.Quality.ORIGINAL || source == SpiderInfo.Quality.ONE_STANDARD
                    || source == SpiderInfo.Quality.TWO_STANDARD) return ORIGINAL;
            if (source == SpiderInfo.Quality.STANDARD) return STANDARD;
            if (source == SpiderInfo.Quality.MIXED) return MIXED;
            if (info.state != DownloadInfo.STATE_FINISH) return UNKNOWN;
            double ratio = info.downloadSizeRatio;
            if (ratio >= 0.96 && ratio <= 1.04) return ORIGINAL;
            switch (DownloadSizeCheck.compare(ratio)) {
                case SMALLER: return STANDARD;
                case CLOSE: return LIKELY_ORIGINAL;
                case LARGER: return MISMATCH;
                default: return UNKNOWN;
            }
        }

        public boolean hasWarning(DownloadInfo info) {
            if (info.state != DownloadInfo.STATE_FINISH || (this != ORIGINAL && this != STANDARD && this != MIXED)) return false;
            DownloadSizeCheck.Result size = DownloadSizeCheck.compare(info.downloadSizeRatio);
            return size == DownloadSizeCheck.Result.LARGER || (this == ORIGINAL && size == DownloadSizeCheck.Result.SMALLER);
        }
    }

    private Quality quality = Quality.ALL;
    public boolean hasQualityFilter() { return quality != Quality.ALL; }
    public int qualityId() { return quality.id; }

    private int state = -1;
    private int category = EhUtils.ALL_CATEGORY;
    private boolean localOnly;
    private int sort = R.id.sort_by_default;
    private final Map<Long, Long> randomOrder = new HashMap<>();
    private final Random random = new Random();

    public void select(int id) {
        for (Language option : Language.OPTIONS) {
            if (option.id == id) {
                language = option;
                return;
            }
        }
        for (Quality option : Quality.values()) {
            if (option.id == id) {
                quality = option;
                return;
            }
        }
        if (id == R.id.all) state = -1;
        else if (id == R.id.download_done) state = DownloadInfo.STATE_FINISH;
        else if (id == R.id.not_started) state = DownloadInfo.STATE_NONE;
        else if (id == R.id.waiting) state = DownloadInfo.STATE_WAIT;
        else if (id == R.id.downloading) state = DownloadInfo.STATE_DOWNLOAD;
        else if (id == R.id.failed) state = DownloadInfo.STATE_FAILED;
        else if (id == R.id.all_kind || id == R.id.local_import || id == R.id.unknown
                || id == R.id.misc || id == R.id.doujinshi || id == R.id.manga
                || id == R.id.artist_cg || id == R.id.game_cg || id == R.id.image_set
                || id == R.id.cosplay || id == R.id.asian_porn || id == R.id.non_h
                || id == R.id.western) {
            localOnly = id == R.id.local_import;
            category = categoryFor(id);
        } else {
            sort = id;
            randomOrder.clear();
        }
    }

    public boolean hasStateFilter() { return state != -1; }

    public void setCategory(int category) {
        this.category = category;
        localOnly = false;
    }

    public List<DownloadInfo> apply(Context context, List<DownloadInfo> source, String query) {
        List<DownloadInfo> result = new ArrayList<>();
        for (DownloadInfo info : source) {
            if (state != -1 && info.state != state) continue;
            if (hasQualityFilter()) {
                Quality actual = Quality.from(info, null);
                if (actual != quality && !(quality == Quality.MISMATCH && actual.hasWarning(info))) continue;
            }
            if (category != EhUtils.ALL_CATEGORY && info.category != category) continue;
            if (localOnly && (info.archiveUri == null || info.archiveUri.isEmpty())) continue;
            if (hasLanguageFilter() && Language.from(context, info) != language) continue;
            if (query != null && !query.isEmpty() && !EhUtils.judgeSuitableTitle(info, query)
                    && !matchesTags(context, info, query)) continue;
            result.add(info);
        }
        if (sort == R.id.sort_by_random) {
            for (DownloadInfo info : result) {
                if (!randomOrder.containsKey(info.gid)) randomOrder.put(info.gid, random.nextLong());
            }
        }
        Collections.sort(result, (left, right) -> {
            if (sort == R.id.sort_by_default) return Long.compare(right.time, left.time);
            if (sort == R.id.sort_by_random) return Long.compare(randomOrder.get(left.gid), randomOrder.get(right.gid));
            int compared = 0;
            if (sort == R.id.sort_by_gallery_id_asc || sort == R.id.sort_by_gallery_id_desc)
                compared = Long.compare(left.gid, right.gid);
            else if (sort == R.id.sort_by_create_time_asc || sort == R.id.sort_by_create_time_desc)
                compared = Long.compare(left.time, right.time);
            else if (sort == R.id.sort_by_rating_asc || sort == R.id.sort_by_rating_desc)
                compared = Float.compare(left.rating, right.rating);
            else if (sort == R.id.sort_by_pages_asc || sort == R.id.sort_by_pages_desc) {
                int leftPages = pageCount(left);
                int rightPages = pageCount(right);
                if (leftPages <= 0) return rightPages <= 0 ? 0 : 1;
                if (rightPages <= 0) return -1;
                compared = Integer.compare(leftPages, rightPages);
            } else if (sort == R.id.sort_by_name_asc || sort == R.id.sort_by_name_desc) {
                if (left.title == null) return right.title == null ? 0 : 1;
                if (right.title == null) return -1;
                compared = left.title.compareToIgnoreCase(right.title);
            } else if (sort == R.id.sort_by_file_size_asc || sort == R.id.sort_by_file_size_desc) {
                if (left.fileSize < 0) return right.fileSize < 0 ? 0 : 1;
                if (right.fileSize < 0) return -1;
                compared = Long.compare(left.fileSize, right.fileSize);
            }
            boolean descending = sort == R.id.sort_by_gallery_id_desc
                    || sort == R.id.sort_by_create_time_desc || sort == R.id.sort_by_rating_desc
                    || sort == R.id.sort_by_name_desc || sort == R.id.sort_by_file_size_desc
                    || sort == R.id.sort_by_pages_desc;
            return descending ? -compared : compared;
        });
        return result;
    }

    private static int pageCount(DownloadInfo info) {
        if ((info.state == DownloadInfo.STATE_DOWNLOAD || info.state == DownloadInfo.STATE_WAIT)
                && info.total > 0) return info.total;
        return info.pages > 0 ? info.pages : info.total;
    }

    /** Read persisted page counts for the whole list before sorting, including off-screen items. */
    public static void loadPageCounts(Context context, List<DownloadInfo> source) {
        for (DownloadInfo info : source) {
            try {
                int pages = 0;
                if (info.archiveUri != null && !info.archiveUri.isEmpty()
                        && !DownloadAlbumImporter.Companion.isLocalAlbum(info)) {
                    UniFile file = UniFile.fromUri(context, Uri.parse(info.archiveUri));
                    if (file != null) {
                        UniRandomAccessFile input = file.createRandomAccessFile("r");
                        A7ZipArchive archive = null;
                        try {
                            archive = A7ZipArchive.create(input);
                            pages = archive.getArchiveEntries().size();
                        } finally {
                            if (archive != null) archive.close();
                            else input.close();
                        }
                    }
                } else {
                    UniFile directory = SpiderDen.getExistingGalleryDownloadDir(info);
                    SpiderInfo header = directory == null ? null : SpiderInfo.readHeader(
                            directory.findFile(SpiderQueen.SPIDER_INFO_FILENAME));
                    if (header != null && header.gid == info.gid
                            && java.util.Objects.equals(header.token, info.token)) pages = header.pages;
                }
                if (pages > 0) info.pages = pages;
            } catch (Exception | LinkageError ignored) {
                // Missing storage must not erase usable in-memory metadata or stop other entries.
            }
        }
    }

    private static boolean matchesTags(Context context, DownloadInfo info, String query) {
        if (DownloadTags.matches(context, info.gid, query)) return true;
        List<String> tags = new ArrayList<>();
        if (info.tgList != null) tags.addAll(info.tgList);
        if (info.simpleTags != null) for (String tag : info.simpleTags) tags.add(tag);
        for (String part : query.trim().toLowerCase(java.util.Locale.ROOT).split("\\s{2,}")) {
            boolean found = DownloadTags.matches(context, info.gid, part);
            for (String tag : tags) if (tag != null && tag.toLowerCase(java.util.Locale.ROOT).contains(part)) {
                found = true;
                break;
            }
            if (!found) return false;
        }
        return true;
    }

    public static void loadFileSizes(Context context, List<DownloadInfo> source) {
        for (DownloadInfo info : source) {
            if (info.fileSize >= 0) continue;
            info.fileSize = readFileSize(context, info);
        }
    }

    /** Storage access can be slow on SAF. Call only from an I/O worker. */
    public static long readFileSize(Context context, DownloadInfo info) {
        try {
            if (info.archiveUri != null && !info.archiveUri.isEmpty()
                    && !DownloadAlbumImporter.Companion.isLocalAlbum(info)) {
                UniFile archive = UniFile.fromUri(context, Uri.parse(info.archiveUri));
                return archive == null ? -1 : archive.length();
            }
            UniFile directory = SpiderDen.getExistingGalleryDownloadDir(info);
            return directory != null && directory.isDirectory() ? folderSize(directory) : -1;
        } catch (Exception ignored) {
            return -1;
        }
    }

    private static long folderSize(UniFile folder) {
        long size = 0;
        UniFile[] files = folder.listFiles();
        if (files != null) for (UniFile file : files) {
            if (file.isDirectory()) size += folderSize(file);
            else if (file.isFile()) size += Math.max(0, file.length());
        }
        return size;
    }

    private static int categoryFor(int id) {
        if (id == R.id.doujinshi) return EhConfig.DOUJINSHI;
        if (id == R.id.manga) return EhConfig.MANGA;
        if (id == R.id.artist_cg) return EhConfig.ARTIST_CG;
        if (id == R.id.game_cg) return EhConfig.GAME_CG;
        if (id == R.id.image_set) return EhConfig.IMAGE_SET;
        if (id == R.id.cosplay) return EhConfig.COSPLAY;
        if (id == R.id.asian_porn) return EhConfig.ASIAN_PORN;
        if (id == R.id.non_h) return EhConfig.NON_H;
        if (id == R.id.western) return EhConfig.WESTERN;
        if (id == R.id.misc) return EhConfig.MISC;
        if (id == R.id.unknown) return EhUtils.UNKNOWN;
        return EhUtils.ALL_CATEGORY;
    }
}
