package com.hippo.ehviewer.client.parser;

import static org.junit.Assert.*;

import com.hippo.ehviewer.client.data.HomeDetail;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.Test;

import java.lang.reflect.Method;

public class EhHomeParserTest {
    @Test public void fundsParseCreditsAndThousandGp() throws Exception {
        assertArrayEquals(new long[]{12345, 6789000}, FundsParser.parse(
                "<p>Available: <b>12,345</b> Credits</p><p>Available: <b>6,789</b> kGP</p>"));
    }

    @Test public void fundsRejectMissingValues() throws Exception {
        try {
            FundsParser.parse("<p>Available: 123 Credits</p>");
            fail("Missing GP must not be displayed as zero");
        } catch (com.hippo.ehviewer.client.exception.EhException expected) { }
    }

    private HomeDetail parseBox(String html) throws Exception {
        Element box = Jsoup.parse("<div class='homebox'>" + html + "</div>").selectFirst(".homebox");
        HomeDetail result = new HomeDetail();
        Method parser = EhHomeParser.class.getDeclaredMethod("parseImageLimits", Element.class, HomeDetail.class);
        parser.setAccessible(true);
        parser.invoke(null, box, result);
        return result;
    }

    @Test public void accountQuotaUsesStructuredValues() throws Exception {
        HomeDetail detail = parseBox("<p>Different wording <strong>1,234</strong> / <strong>50,000</strong></p><p>Cost <strong>2,468</strong></p>");
        assertEquals(1234, detail.getUsed());
        assertEquals(50000, detail.getTotal());
        assertEquals(2468, detail.resetCost());
        assertFalse(detail.isIpBased());
    }

    @Test public void quotaWithoutResetPriceStillShowsCounts() throws Exception {
        HomeDetail detail = parseBox("<p><strong>0</strong> / <strong>5,000</strong></p>");
        assertEquals(0, detail.getUsed());
        assertEquals(5000, detail.getTotal());
        assertEquals(-1, detail.resetCost());
    }

    @Test public void ipUnlockDoesNotHideReportedCounts() throws Exception {
        HomeDetail detail = parseBox("<p>You are currently at 123 towards a limit of 5,000</p>"
                + "<p>Unlock for <strong>20,000</strong> GP</p><input name='reset_imagelimit'>");
        assertTrue(detail.isIpBased());
        assertEquals(123, detail.getUsed());
        assertEquals(5000, detail.getTotal());
        assertEquals(20000, detail.resetCost());
    }

    @Test public void ipQuotaUsesUnlockCost() throws Exception {
        HomeDetail detail = parseBox("<p>Unlock for <strong>20,000</strong> GP</p><input name='reset_imagelimit'>");
        assertEquals(-1, detail.getUsed());
        assertEquals(-1, detail.getTotal());
        assertTrue(detail.isIpBased());
        assertEquals(20000, detail.resetCost());
        assertFalse(detail.isIpRestricted());
    }

    @Test public void ipRestrictionRequiresExplicitWarning() throws Exception {
        HomeDetail detail = parseBox("<p>your IP is currently restricted to lower-resolution images.</p><p><strong>20,000</strong></p><input name='reset_imagelimit'>");
        assertTrue(detail.isIpBased());
        assertTrue(detail.isIpRestricted());
    }

    @Test public void explanatoryIpTextIsNotEnough() throws Exception {
        HomeDetail detail = parseBox("<p>Clearing cookies will revert you to IP-based limits.</p>");
        assertFalse(detail.isIpBased());
        assertEquals(-1, detail.getTotal());
    }
}
