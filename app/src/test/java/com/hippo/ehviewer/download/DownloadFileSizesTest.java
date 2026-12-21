package com.hippo.ehviewer.download;

import android.app.Application;
import android.os.Looper;
import android.widget.TextView;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.spider.SpiderDen;
import com.hippo.ehviewer.ui.scene.download.part.DownloadAdapter;
import com.hippo.ehviewer.ui.scene.download.part.DownloadListProjection;
import com.hippo.unifile.UniFile;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.rules.TemporaryFolder;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.LooperMode;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;

/** Public sorting results after reading actual persisted download directories. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class,
        shadows = DownloadFileSizesTest.DownloadDirectories.class)
public class DownloadFileSizesTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void originalDirectorySizesSortInBothDirections() throws Exception {
        DownloadDirectories.directories.clear();
        DownloadInfo small = download(10);
        DownloadInfo large = download(20);
        DownloadInfo unknown = download(30);
        File smallDir = directory(small);
        Files.write(new File(smallDir, "00000001.jpg").toPath(), new byte[7]);
        File largeDir = directory(large);
        Files.write(new File(largeDir, "00000001.jpg").toPath(), new byte[11]);
        File nested = new File(largeDir, "nested");
        org.junit.Assert.assertTrue(nested.mkdir());
        Files.write(new File(nested, "00000002.jpg").toPath(), new byte[13]);
        List<DownloadInfo> source = Arrays.asList(unknown, large, small);
        DownloadListProjection.loadFileSizes(RuntimeEnvironment.getApplication(), source);
        assertEquals(7, small.fileSize);
        assertEquals(24, large.fileSize);
        assertEquals(-1, unknown.fileSize);
        DownloadListProjection projection = new DownloadListProjection();
        projection.select(R.id.sort_by_file_size_asc);
        assertEquals(Arrays.asList(small, large, unknown), projection.apply(null, source, null));
        projection.select(R.id.sort_by_file_size_desc);
        assertEquals(Arrays.asList(large, small, unknown), projection.apply(null, source, null));
        assertEquals(Arrays.asList(unknown, large, small), source);
    }

    @Test @LooperMode(LooperMode.Mode.PAUSED)
    public void recycledRowIgnoresPendingSizeAndRebindShowsCompletedSize() throws Exception {
        DownloadInfo info = download(88);
        Files.write(new File(directory(info), "page.jpg").toPath(), new byte[2048]);
        TextView size = new TextView(RuntimeEnvironment.getApplication());
        DownloadAdapter.bindFileSize(size, info);
        ((Future<?>) size.getTag()).get(5, TimeUnit.SECONDS);
        DownloadAdapter.bindFileSize(size, new DownloadInfo(89));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(TextView.GONE, size.getVisibility());
        assertEquals(0, size.length());
        DownloadAdapter.bindFileSize(size, info);
        ((Future<?>) size.getTag()).get(5, TimeUnit.SECONDS);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(TextView.VISIBLE, size.getVisibility());
        assertEquals("2.0 KiB", size.getText().toString());
        assertEquals(2048, info.fileSize);
    }

    @Test public void importedArchiveUsesItsOwnLength() throws Exception {
        DownloadInfo info = download(42);
        File archive = temporary.newFile("book.zip");
        Files.write(archive.toPath(), new byte[1234]);
        info.archiveUri = "content://test.documents/book.zip";
        com.hippo.unifile.UriHandler handler = (context, uri) ->
                info.archiveUri.equals(uri.toString()) ? UniFile.fromFile(archive) : null;
        UniFile.addUriHandler(handler);
        try {
            assertEquals(1234, DownloadListProjection.readFileSize(RuntimeEnvironment.getApplication(), info));
        } finally {
            UniFile.removeUriHandler(handler);
        }
    }

    @Test public void restartRestoresPagesForAllEntriesBeforeSorting() throws Exception {
        DownloadDirectories.directories.clear();
        DownloadInfo shortBook = download(10);
        DownloadInfo longBook = download(20);
        DownloadInfo unknown = download(30);
        writeHeader(directory(shortBook), 10, "token", 12);
        writeHeader(directory(longBook), 20, "token", 80);
        // A mismatched sidecar must not supply a plausible but incorrect count.
        writeHeader(directory(unknown), 999, "token", 1);
        List<DownloadInfo> source = Arrays.asList(unknown, longBook, shortBook);
        DownloadListProjection.loadPageCounts(RuntimeEnvironment.getApplication(), source);
        assertEquals(12, shortBook.pages);
        assertEquals(80, longBook.pages);
        DownloadListProjection projection = new DownloadListProjection();
        projection.select(R.id.sort_by_pages_asc);
        assertEquals(Arrays.asList(shortBook, longBook, unknown), projection.apply(null, source, null));
        projection.select(R.id.sort_by_pages_desc);
        assertEquals(Arrays.asList(longBook, shortBook, unknown), projection.apply(null, source, null));
    }

    @Test public void integrityReportFindsDuplicatesBackupsTemporaryEmptyMissingAndOverflowPages() throws Exception {
        DownloadDirectories.directories.clear();
        DownloadInfo info = download(91);
        info.pages = 3;
        File folder = directory(info);
        Files.write(new File(folder, "00000001.jpg").toPath(), new byte[]{1});
        Files.write(new File(folder, "00000001.png").toPath(), new byte[]{1});
        Files.write(new File(folder, "00000003.webp").toPath(), new byte[0]);
        Files.write(new File(folder, "00000004.jpg").toPath(), new byte[]{1});
        Files.write(new File(folder, ".backup-00000002.jpg").toPath(), new byte[]{1});
        Files.write(new File(folder, ".upgrade-2-test.jpg").toPath(), new byte[]{1});
        List<String> issues = LocalQualityScanner.inspectFiles(info);
        org.junit.Assert.assertTrue(issues.toString(), issues.stream().anyMatch(s -> s.contains("第 00000001 页存在 2 种格式重复")));
        org.junit.Assert.assertTrue(issues.toString(), issues.stream().anyMatch(s -> s.contains("零字节文件：00000003.webp")));
        org.junit.Assert.assertTrue(issues.toString(), issues.stream().anyMatch(s -> s.contains("越界页文件：00000004.jpg")));
        org.junit.Assert.assertTrue(issues.toString(), issues.stream().anyMatch(s -> s.contains("缺页 00000002")));
        org.junit.Assert.assertTrue(issues.toString(), issues.stream().anyMatch(s -> s.contains(".backup-00000002.jpg")));
        org.junit.Assert.assertTrue(issues.toString(), issues.stream().anyMatch(s -> s.contains(".upgrade-2-test.jpg")));
    }

    private static DownloadInfo download(long gid) {
        DownloadInfo info = new DownloadInfo(gid);
        info.token = "token";
        info.state = DownloadInfo.STATE_FINISH;
        return info;
    }

    private File directory(DownloadInfo info) throws Exception {
        File folder = temporary.newFolder(Long.toString(info.gid));
        DownloadDirectories.directories.put(info.gid, UniFile.fromFile(folder));
        return folder;
    }

    private static void writeHeader(File folder, long gid, String token, int pages) throws Exception {
        String text = "VERSION2\n00000000\n" + gid + "\n" + token + "\nhttps://example.org\n1\n20\n" + pages + "\n";
        Files.write(new File(folder, ".ehviewer").toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    @Implements(SpiderDen.class)
    public static class DownloadDirectories {
        static final Map<Long, UniFile> directories = new HashMap<>();
        @Implementation public static UniFile getGalleryDownloadDir(GalleryInfo info) {
            return directories.get(info.gid);
        }
        @Implementation public static UniFile getExistingGalleryDownloadDir(GalleryInfo info) {
            return directories.get(info.gid);
        }
    }
}
