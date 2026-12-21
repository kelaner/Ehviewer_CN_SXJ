package com.hippo.ehviewer.download;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.hippo.ehviewer.ui.scene.download.part.DownloadLocalTagDialog;

import org.junit.Test;

public class LocalQualityRulesTest {
    @Test public void originalBoundaryIncludesFivePercentDifference() {
        assertEquals(DownloadSizeCheck.Result.SMALLER, DownloadSizeCheck.classify(0.9499));
        assertEquals(DownloadSizeCheck.Result.ORIGINAL, DownloadSizeCheck.classify(0.95));
        assertEquals(DownloadSizeCheck.Result.ORIGINAL, DownloadSizeCheck.classify(1.05));
        assertEquals(DownloadSizeCheck.Result.CLOSE, DownloadSizeCheck.classify(1.0501));
        assertEquals(DownloadSizeCheck.Result.LARGER, DownloadSizeCheck.classify(1.2001));
        assertEquals(DownloadSizeCheck.Result.UNKNOWN, DownloadSizeCheck.classify(0));
    }

    @Test public void artistDefaultUsesBracketValueAndAliasWhenPresent() {
        assertEquals("Artist Name", DownloadLocalTagDialog.artistFromTitle("[Artist Name] Title"));
        assertEquals("Artist Name", DownloadLocalTagDialog.artistFromTitle("[Circle(Artist Name)] Title"));
        assertNull(DownloadLocalTagDialog.artistFromTitle("Title without tags"));
    }
}
