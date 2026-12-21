package com.hippo.ehviewer.spider;

import com.hippo.ehviewer.download.DownloadCostGuard;
import org.jsoup.Jsoup;
import java.io.IOException;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;
import okhttp3.Response;

/** Inspect fullimg and the image host without consuming the stream to be saved. */
final class OriginalImageResponse {
    enum Kind { IMAGE, REDIRECT, GP, QUOTA, PAYMENT, ACCESS, LIMITED, EXPIRED, SERVER, UNKNOWN }

    private static final Pattern GP = Pattern.compile(
            "(?i)\\b(?:insufficient|(?:not|don't) (?:have )?enough|too (?:few|little)) (?:available )?(?:gp|gallery points?)\\b"
                    + "|\\b(?:gp|gallery points?) balance (?:is )?(?:too low|insufficient)\\b");
    private static final Pattern QUOTA = Pattern.compile(
            "(?i)(?:exceeded|reached|used up|exhausted).{0,50}(?:image|viewing|download) (?:limit|quota)"
                    + "|(?:image|viewing|download) (?:limit|quota).{0,30}(?:exceeded|reached|exhausted)");
    private static final Pattern PAYMENT = Pattern.compile("(?i)\\b(?:costs?|spend|pay|charge|price|required)\\b");

    final Kind kind;
    final String value;

    private OriginalImageResponse(Kind kind, String value) {
        this.kind = kind;
        this.value = value;
    }

    static OriginalImageResponse inspect(Response response) throws IOException {
        int code = response.code();
        if (code == 509) return result(Kind.QUOTA);
        if (code == 429) return result(Kind.LIMITED);
        if (code >= 500) return result(Kind.SERVER);
        if (response.isRedirect()) {
            String location = response.header("Location");
            HttpUrl url = location == null ? null : response.request().url().resolve(location);
            if (url == null || location.trim().isEmpty()) return result(Kind.UNKNOWN);
            String path = url.encodedPath();
            if (path.endsWith("/509.gif") || path.endsWith("/509s.gif")) return result(Kind.QUOTA);
            if (path.contains("login.php") || "login".equalsIgnoreCase(url.queryParameter("act"))) return result(Kind.ACCESS);
            return new OriginalImageResponse(Kind.REDIRECT, url.toString());
        }
        if (response.body() != null) {
            if (code == 200 && isImage(response.peekBody(16).bytes())) return result(Kind.IMAGE);
            String text = Jsoup.parse(response.peekBody(16384).string()).text();
            if (QUOTA.matcher(text).find()) return result(Kind.QUOTA);
            if (GP.matcher(text).find()) return result(Kind.GP);
            if (code == 402 || PAYMENT.matcher(text).find()) {
                String price = DownloadCostGuard.originalPrice(text, 0);
                if (price != null) return new OriginalImageResponse(Kind.PAYMENT, price);
            }
        }
        if (code == 401 || code == 403) return result(Kind.ACCESS);
        if (code == 404 || code == 410) return result(Kind.EXPIRED);
        return result(Kind.UNKNOWN);
    }

    private static OriginalImageResponse result(Kind kind) {
        return new OriginalImageResponse(kind, null);
    }

    private static boolean isImage(byte[] b) {
        if (b.length < 12) return false;
        String header = new String(b, java.nio.charset.StandardCharsets.ISO_8859_1);
        return header.startsWith("\u00ff\u00d8\u00ff") || header.startsWith("\u0089PNG\r\n\032\n")
                || header.startsWith("GIF87a") || header.startsWith("GIF89a") || header.startsWith("BM")
                || (header.startsWith("RIFF") && header.startsWith("WEBP", 8))
                || header.startsWith("ftypavif", 4) || header.startsWith("ftypavis", 4)
                || header.startsWith("ftypheic", 4) || header.startsWith("ftypmif1", 4);
    }
}
