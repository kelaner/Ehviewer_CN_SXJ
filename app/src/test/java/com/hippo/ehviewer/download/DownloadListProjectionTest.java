package com.hippo.ehviewer.download;

import com.hippo.ehviewer.R;
import com.hippo.ehviewer.client.EhConfig;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.ui.scene.download.part.DownloadListProjection;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/** Regression contracts for preserving active conditions across a changed download source. */
public class DownloadListProjectionTest {
    @Test public void languageCombinesWithQualityAndResetsIndependently() {
        DownloadListProjection view = new DownloadListProjection();
        DownloadInfo chinese = item(1, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        chinese.simpleLanguage = "zh";
        chinese.downloadQuality = SpiderInfo.Quality.ORIGINAL;
        DownloadInfo japanese = item(2, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        japanese.simpleTags = new String[]{"language:translated", "language:japanese"};
        japanese.downloadQuality = SpiderInfo.Quality.ORIGINAL;
        DownloadInfo other = item(3, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        other.simpleLanguage = "sv";
        DownloadInfo unknown = item(4, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        DownloadInfo korean = item(5, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        korean.simpleLanguage = "KO";
        DownloadInfo english = item(6, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        english.simpleLanguage = "EN";
        List<DownloadInfo> source = Arrays.asList(chinese, japanese, other, unknown, korean, english);
        view.select(R.id.sort_by_gallery_id_desc);
        view.select(R.id.language_english);
        assertEquals(Arrays.asList(6L), ids(view.apply(null, source, null)));
        view.select(R.id.language_other);
        assertEquals(Arrays.asList(5L, 4L, 3L), ids(view.apply(null, source, null)));
        view.select(R.id.quality_original);
        assertEquals(0, view.apply(null, source, null).size());
        view.select(R.id.language_japanese);
        assertEquals(Arrays.asList(2L), ids(view.apply(null, source, null)));
        view.select(R.id.language_chinese);
        assertEquals(Arrays.asList(1L), ids(view.apply(null, source, null)));
        view.select(R.id.language_all);
        assertEquals(Arrays.asList(2L, 1L), ids(view.apply(null, source, null)));
    }

    @Test public void sizeMatchNeverOverridesKnownSourceAndIncludesBothBoundaries() {
        DownloadListProjection view = new DownloadListProjection();
        List<DownloadInfo> source = new ArrayList<>();
        for (double ratio : new double[]{0.959, 0.96, 1.04, 1.041, 1, 1, 1, 0.79, 1}) {
            DownloadInfo info = item(source.size() + 1, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
            info.downloadSizeRatio = ratio;
            source.add(info);
        }
        source.get(4).downloadQuality = SpiderInfo.Quality.STANDARD;
        source.get(5).archiveUri = "content://archive";
        source.get(6).state = DownloadInfo.STATE_FAILED;
        view.select(R.id.sort_by_gallery_id_desc);
        view.select(R.id.quality_original);
        assertEquals(Arrays.asList(9L, 3L, 2L), ids(view.apply(null, source, null)));
        view.select(R.id.quality_likely_original);
        assertEquals(Arrays.asList(4L, 1L), ids(view.apply(null, source, null)));
        view.select(R.id.quality_standard);
        assertEquals(Arrays.asList(8L, 5L), ids(view.apply(null, source, null)));
        view.select(R.id.quality_unknown);
        assertEquals(Arrays.asList(7L, 6L), ids(view.apply(null, source, null)));
        view.select(R.id.failed);
        view.select(R.id.quality_all);
        assertEquals(Arrays.asList(7L), ids(view.apply(null, source, null)));
    }

    @Test public void sizeWarningsAreSearchableAlongsideSourceLabels() {
        DownloadListProjection view = new DownloadListProjection();
        DownloadInfo info = item(1, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        info.downloadSizeRatio = 0.5;
        info.downloadQuality = SpiderInfo.Quality.ORIGINAL;
        view.select(R.id.quality_mismatch);
        assertEquals(1, view.apply(null, Arrays.asList(info), null).size());
        view.select(R.id.quality_original);
        assertEquals(1, view.apply(null, Arrays.asList(info), null).size());
        info.downloadQuality = SpiderInfo.Quality.MIXED;
        assertEquals(0, view.apply(null, Arrays.asList(info), null).size());
        view.select(R.id.quality_mixed);
        assertEquals(1, view.apply(null, Arrays.asList(info), null).size());
    }

    private static DownloadInfo item(long gid, int state, int category) {
        DownloadInfo info = new DownloadInfo(gid);
        info.state = state;
        info.category = category;
        return info;
    }

    private static List<Long> ids(List<DownloadInfo> items) {
        List<Long> result = new ArrayList<>();
        for (DownloadInfo info : items) result.add(info.gid);
        return result;
    }

    @Test
    public void sortingSurvivesDeletionAndIncludesNewSourceItems() {
        DownloadListProjection view = new DownloadListProjection();
        view.select(R.id.sort_by_gallery_id_asc);
        List<DownloadInfo> source = new ArrayList<>(Arrays.asList(
                item(30, DownloadInfo.STATE_FINISH, EhConfig.MANGA),
                item(10, DownloadInfo.STATE_FINISH, EhConfig.MANGA),
                item(20, DownloadInfo.STATE_FINISH, EhConfig.MANGA)));
        assertEquals(Arrays.asList(10L, 20L, 30L), ids(view.apply(null, source, null)));
        source.remove(2);
        source.add(item(5, DownloadInfo.STATE_FINISH, EhConfig.MANGA));
        assertEquals(Arrays.asList(5L, 10L, 30L), ids(view.apply(null, source, null)));
    }

    @Test
    public void pageSortingKeepsUnknownPagesLastInBothDirections() {
        DownloadListProjection view = new DownloadListProjection();
        DownloadInfo shortGallery = item(10, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        shortGallery.total = 200; // Persisted metadata replaces stale runtime totals.
        shortGallery.pages = 12;
        shortGallery.finished = 1;
        DownloadInfo longGallery = item(20, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        longGallery.total = -1;
        longGallery.pages = 80; // Metadata is the fallback before download totals are known.
        longGallery.finished = 0;
        DownloadInfo unknown = item(30, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        List<DownloadInfo> source = Arrays.asList(unknown, longGallery, shortGallery);
        view.select(R.id.sort_by_pages_asc);
        assertEquals(Arrays.asList(10L, 20L, 30L), ids(view.apply(null, source, null)));
        view.select(R.id.sort_by_pages_desc);
        assertEquals(Arrays.asList(20L, 10L, 30L), ids(view.apply(null, source, null)));
        assertEquals(Arrays.asList(30L, 20L, 10L), ids(source));
    }

    @Test
    public void activeDownloadUsesLiveTotalAndGalleryMetadataIsCopied() {
        com.hippo.ehviewer.client.data.GalleryInfo gallery =
                new com.hippo.ehviewer.client.data.GalleryInfo();
        gallery.pages = 37;
        DownloadInfo copied = new DownloadInfo(gallery);
        assertEquals(37, copied.pages);
        gallery.pages = 0;
        copied.updateInfo(gallery);
        assertEquals(37, copied.pages);
        DownloadListProjection view = new DownloadListProjection();
        DownloadInfo active = item(10, DownloadInfo.STATE_DOWNLOAD, EhConfig.MANGA);
        active.total = 12;
        active.pages = 200;
        DownloadInfo fallback = item(20, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        fallback.total = 80;
        view.select(R.id.sort_by_pages_asc);
        assertEquals(Arrays.asList(10L, 20L), ids(view.apply(null, Arrays.asList(fallback, active), null)));
        view.select(R.id.sort_by_pages_desc);
        assertEquals(Arrays.asList(20L, 10L), ids(view.apply(null, Arrays.asList(active, fallback), null)));
    }

    @Test
    public void randomSortingKeepsOrderAcrossRefreshAndComposesWithFilters() {
        DownloadListProjection view = new DownloadListProjection();
        List<DownloadInfo> source = new ArrayList<>();
        for (int i = 0; i < 20; i++) source.add(item(i, DownloadInfo.STATE_FINISH, EhConfig.MANGA));
        source.add(item(100, DownloadInfo.STATE_WAIT, EhConfig.MANGA));
        source.add(item(200, DownloadInfo.STATE_FINISH, EhConfig.DOUJINSHI));
        List<Long> original = ids(source);
        view.select(R.id.sort_by_random);
        List<Long> first = ids(view.apply(null, source, null));
        assertEquals(first, ids(view.apply(null, source, null)));
        List<Long> sorted = new ArrayList<>(first);
        java.util.Collections.sort(sorted);
        assertEquals(original, sorted);
        assertEquals(original, ids(source));
        view.select(R.id.download_done);
        view.select(R.id.manga);
        first.remove(Long.valueOf(100));
        first.remove(Long.valueOf(200));
        assertEquals(first, ids(view.apply(null, source, null)));
        source.remove(0);
        first.remove(Long.valueOf(0));
        assertEquals(first, ids(view.apply(null, source, null)));
    }

    @Test
    public void filteringSurvivesDeletionAndTracksStateChanges() {
        DownloadListProjection view = new DownloadListProjection();
        view.select(R.id.download_done);
        DownloadInfo first = item(10, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        DownloadInfo waiting = item(20, DownloadInfo.STATE_WAIT, EhConfig.MANGA);
        DownloadInfo last = item(30, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
        List<DownloadInfo> source = new ArrayList<>(Arrays.asList(first, waiting, last));
        assertEquals(Arrays.asList(10L, 30L), ids(view.apply(null, source, null)));
        source.remove(first);
        assertEquals(Arrays.asList(30L), ids(view.apply(null, source, null)));
        waiting.state = DownloadInfo.STATE_FINISH;
        assertEquals(Arrays.asList(20L, 30L), ids(view.apply(null, source, null)));
    }

    @Test
    public void sortAndBothFiltersComposeInEitherSelectionOrderAfterDeletion() {
        for (boolean sortingFirst : new boolean[]{true, false}) {
            DownloadListProjection view = new DownloadListProjection();
            if (sortingFirst) view.select(R.id.sort_by_gallery_id_desc);
            view.select(R.id.download_done);
            view.select(R.id.manga);
            if (!sortingFirst) view.select(R.id.sort_by_gallery_id_desc);
            DownloadInfo deleted = item(30, DownloadInfo.STATE_FINISH, EhConfig.MANGA);
            List<DownloadInfo> source = new ArrayList<>(Arrays.asList(
                    item(10, DownloadInfo.STATE_FINISH, EhConfig.MANGA),
                    item(50, DownloadInfo.STATE_WAIT, EhConfig.MANGA),
                    item(40, DownloadInfo.STATE_FINISH, EhConfig.DOUJINSHI),
                    deleted,
                    item(20, DownloadInfo.STATE_FINISH, EhConfig.MANGA)));
            assertEquals(Arrays.asList(30L, 20L, 10L), ids(view.apply(null, source, null)));
            source.remove(deleted);
            assertEquals(Arrays.asList(20L, 10L), ids(view.apply(null, source, null)));
            view.select(R.id.all);
            assertEquals(Arrays.asList(50L, 20L, 10L), ids(view.apply(null, source, null)));
        }
    }
}
