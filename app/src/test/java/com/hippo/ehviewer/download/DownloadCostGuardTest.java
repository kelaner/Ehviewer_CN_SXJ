package com.hippo.ehviewer.download;

import org.junit.Test;
import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class DownloadCostGuardTest {
    @Test public void recognizesFreeOffersAndRequiresConfirmationForUnknownCurrencies() {
        assertTrue(DownloadCostGuard.isFree("Free!"));
        assertTrue(DownloadCostGuard.isFree("0 GP"));
        assertFalse(DownloadCostGuard.isFree("0 GP + 2 Credits"));
        assertFalse(DownloadCostGuard.isFree("1 token"));
        assertFalse(DownloadCostGuard.isFree(null));
        assertNull(DownloadCostGuard.originalPrice("Download original 1600 x 1200 335.9 KB source</a>", 0));
        assertEquals("12 GP", DownloadCostGuard.originalPrice("0 C + <b>12 GP</b>", 0));
        assertEquals("1 Hath", DownloadCostGuard.originalPrice("1 Hath", 0));
        assertEquals("25 tokens", DownloadCostGuard.originalPrice("Cost: 25 tokens", 0));
        assertNull(DownloadCostGuard.originalPrice("Price: 0 GP", 0));
    }

    @Test public void fallingBalanceInEitherCurrencyStopsTheTaskEvenIfTheOtherIncreases() {
        for (long[] current : new long[][]{{99, 3000}, {101, 1000}}) {
            AtomicInteger calls = new AtomicInteger();
            DownloadCostGuard guard = new DownloadCostGuard(
                    () -> calls.getAndIncrement() == 0 ? new long[]{100, 2000} : current,
                    DownloadCostGuard::cancel);
            assertTrue(guard.allow(null, false));
            assertFalse(guard.allow(null, true));
            assertArrayEquals(current, guard.after);
            assertFalse(guard.allow(null, false));
        }
    }

    @Test public void shortDownloadChecksAgainAfterTheLastPage() {
        AtomicInteger calls = new AtomicInteger();
        DownloadCostGuard guard = new DownloadCostGuard(
                () -> new long[]{calls.incrementAndGet() < 3 ? 5 : 4, 1000}, DownloadCostGuard::cancel);
        assertTrue(guard.allow(null, false));
        assertTrue(guard.allow(null, true));
        assertTrue(guard.allow(null, true));
        guard.finish();
        assertArrayEquals(new long[]{4, 1000}, guard.after);
    }

    @Test public void stableBalanceAndFreePagesDoNotPrompt() {
        DownloadCostGuard guard = new DownloadCostGuard(() -> new long[]{5, 1000}, g -> fail());
        assertTrue(guard.allow(null, false));
        assertTrue(guard.allow("Free", true));
    }

    @Test public void failedCheckDoesNotSilentlyAuthorizeCharges() {
        DownloadCostGuard guard = new DownloadCostGuard(() -> { throw new IOException(); }, DownloadCostGuard::cancel);
        assertFalse(guard.allow(null, false));
    }

    @Test(timeout = 5000) public void workersWaitForOneDecisionAndNewTasksNeedFreshApproval() throws Exception {
        CountDownLatch shown = new CountDownLatch(1);
        AtomicInteger prompts = new AtomicInteger();
        DownloadCostGuard guard = new DownloadCostGuard(null, g -> {
            prompts.incrementAndGet();
            shown.countDown();
        });
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = pool.submit(() -> guard.allow("1 GP", false));
            assertTrue(shown.await(2, TimeUnit.SECONDS));
            Future<Boolean> second = pool.submit(() -> guard.allow(null, false));
            assertFalse(first.isDone());
            assertFalse(second.isDone());
            guard.approve();
            assertTrue(first.get());
            assertTrue(second.get());
            assertEquals(1, prompts.get());
            assertFalse(new DownloadCostGuard(null, DownloadCostGuard::cancel).allow("1 GP", false));
        } finally {
            guard.cancel();
            pool.shutdownNow();
        }
    }
}
