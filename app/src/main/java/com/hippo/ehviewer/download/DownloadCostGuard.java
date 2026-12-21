package com.hippo.ehviewer.download;

import com.hippo.util.ExceptionUtils;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One decision per download attempt, shared by all its workers. */
public final class DownloadCostGuard {
    public interface Balances { long[] read() throws Throwable; }
    public interface Prompt { void show(DownloadCostGuard guard); }

    private static final Pattern FREE = Pattern.compile(
            "(?i)^(?:cost:\\s*)?(?:free!?|no charge|0+(?:\\.0+)?(?:\\s*[a-z]+)?)$");
    private static final Pattern PRICE = Pattern.compile(
            "(?i)\\b[0-9][0-9,.]*\\s*(?:k?gp|credits?|hath|c)\\b"
                    + "|\\b(?:costs?|price|spend|pay|charge)\\s*:?\\s*[0-9][0-9,.]*\\s*[a-z]+\\b");
    private static final long INTERVAL = TimeUnit.SECONDS.toNanos(5);
    private final Balances balances;
    private final Prompt prompt;
    private final CountDownLatch decision = new CountDownLatch(1);
    private volatile boolean cancelled;
    private volatile boolean approved;
    private long[] previous;
    private long lastCheck;
    private boolean checkedFirstPage;
    private boolean pendingCheck;
    String quote;
    long[] before, after;

    public DownloadCostGuard(Balances balances, Prompt prompt) {
        this.balances = balances;
        this.prompt = prompt;
    }

    public static boolean isFree(String cost) {
        return cost != null && FREE.matcher(cost.trim()).matches();
    }

    public static String originalPrice(String html, int linkEnd) {
        int end = html.indexOf("</div>", linkEnd);
        String text = html.substring(linkEnd, Math.min(linkEnd + 512, end < 0 ? html.length() : end))
                .replaceAll("<[^>]*>", " ").replace("&nbsp;", " ");
        Matcher match = PRICE.matcher(text);
        while (match.find()) {
            String amount = match.group().replaceFirst("^[^0-9]+", "");
            if (!isFree(amount)) return amount;
        }
        return null;
    }

    public synchronized void finish() {
        if (pendingCheck) {
            checkedFirstPage = false;
            allow(null, true);
        }
    }

    // Only workers take this lock. UI decisions never wait for a network call.
    public synchronized boolean allow(String price, boolean completedPage) {
        if (cancelled || Thread.currentThread().isInterrupted()) return false;
        if (approved) return true;
        if (price != null && !isFree(price)) {
            quote = price;
        } else {
            if (balances == null) return true;
            if (completedPage) pendingCheck = true;
            if (previous != null && (!completedPage || checkedFirstPage)
                    && System.nanoTime() - lastCheck < INTERVAL) return true;
            try {
                long[] current = balances.read();
                pendingCheck = false;
                lastCheck = System.nanoTime();
                if (completedPage) checkedFirstPage = true;
                if (previous == null || (current[0] >= previous[0] && current[1] >= previous[1])) {
                    previous = current;
                    return !cancelled;
                }
                before = previous;
                after = current;
            } catch (Throwable error) {
                ExceptionUtils.throwIfFatal(error);
                // Without a reliable balance, ask before continuing unmonitored.
            }
        }
        if (cancelled || Thread.currentThread().isInterrupted()) return false;
        prompt.show(this);
        try {
            decision.await();
            return approved && !cancelled;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public void approve() {
        approved = true;
        decision.countDown();
    }

    public void cancel() {
        cancelled = true;
        decision.countDown();
    }
}
