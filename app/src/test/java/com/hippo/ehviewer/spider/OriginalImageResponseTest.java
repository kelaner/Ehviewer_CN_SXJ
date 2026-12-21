package com.hippo.ehviewer.spider;

import org.junit.Test;
import java.io.IOException;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import static com.hippo.ehviewer.spider.OriginalImageResponse.Kind.*;
import static org.junit.Assert.*;

public class OriginalImageResponseTest {
    private static Response.Builder response(int code, String text) {
        return new Response.Builder().request(new Request.Builder().url("https://example.org/fullimg.php").build())
                .protocol(Protocol.HTTP_1_1).code(code).message("")
                .body(ResponseBody.create(MediaType.parse("text/html"), text));
    }

    private static OriginalImageResponse.Kind kind(int code, String text) throws IOException {
        try (Response r = response(code, text).build()) {
            return OriginalImageResponse.inspect(r).kind;
        }
    }

    @Test public void onlyExplicitInsufficientFundsIsGp() throws IOException {
        assertEquals(GP, kind(200, "You have insufficient GP"));
        assertEquals(GP, kind(200, "You do not have enough GP to download this image."));
        assertEquals(GP, kind(200, "You don't have enough Gallery Points."));
        assertEquals(QUOTA, kind(200, "Image limit exceeded. Not enough GP to reset."));
        assertEquals(GP, kind(403, "Not enough <strong>GP</strong>"));
        assertEquals(UNKNOWN, kind(200, "Current balance: 0 GP"));
        assertEquals(UNKNOWN, kind(302, ""));
        assertEquals(UNKNOWN, kind(200, ""));
    }

    @Test public void handlesQuotaAndStatusCodesSeparately() throws IOException {
        assertEquals(QUOTA, kind(509, ""));
        assertEquals(QUOTA, kind(200, "You have exceeded your image viewing limit."));
        assertEquals(ACCESS, kind(403, "Access denied"));
        assertEquals(LIMITED, kind(429, ""));
        assertEquals(EXPIRED, kind(410, ""));
        assertEquals(SERVER, kind(503, ""));
    }

    @Test public void resolvesRedirectsAndRecognizesQuotaPlaceholder() throws IOException {
        try (Response r = response(302, "").header("Location", "/images/page.jpg").build()) {
            assertEquals("https://example.org/images/page.jpg", OriginalImageResponse.inspect(r).value);
        }
        try (Response r = response(302, "").header("Location", "/img/509.gif").build()) {
            assertEquals(QUOTA, OriginalImageResponse.inspect(r).kind);
        }
    }

    @Test public void quoteIsNotAnInsufficientFundsError() throws IOException {
        try (Response r = response(402, "This download costs 20 GP").build()) {
            OriginalImageResponse result = OriginalImageResponse.inspect(r);
            assertEquals(PAYMENT, result.kind);
            assertEquals("20 GP", result.value);
        }
    }

    @Test public void directImageIsStillReadableAndHtmlCannotMasqueradeAsImage() throws IOException {
        byte[] image = new byte[32];
        image[0] = (byte) 255;
        image[1] = (byte) 216;
        image[2] = (byte) 255;
        try (Response r = response(200, "").body(ResponseBody.create(null, image)).build()) {
            assertEquals(IMAGE, OriginalImageResponse.inspect(r).kind);
            assertArrayEquals(image, r.body().bytes());
        }
        try (Response r = response(200, "").body(ResponseBody.create(MediaType.parse("image/jpeg"), "<html>error</html>")).build()) {
            assertEquals(UNKNOWN, OriginalImageResponse.inspect(r).kind);
        }
    }
}
