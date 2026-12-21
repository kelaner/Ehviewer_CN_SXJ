package com.hippo.ehviewer.download;

import com.hippo.unifile.UniFile;

import java.util.BitSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DownloadSizeCheck {
    public enum Result { UNKNOWN, SMALLER, CLOSE, ORIGINAL, LARGER }

    public static Result compare(double ratio) {
        if (ratio <= 0) return Result.UNKNOWN;
        if (ratio < 0.8) return Result.SMALLER;
        if (ratio > 1.2) return Result.LARGER;
        return Result.CLOSE;
    }

    public static boolean isOriginalRatio(double ratio) {
        return ratio >= 0.95 && ratio <= 1.05;
    }

    public static Result classify(double ratio) {
        if (isOriginalRatio(ratio)) return Result.ORIGINAL;
        if (ratio > 0 && ratio < 0.95) return Result.SMALLER;
        return compare(ratio);
    }

    private static final Pattern SIZE = Pattern.compile(
            "([0-9]+(?:,[0-9]{3})*(?:\\.[0-9]+)?)\\s*([KMGT]?)(i?)B", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAGE = Pattern.compile("([0-9]{8})\\.(?:jpe?g|png|gif|webp)", Pattern.CASE_INSENSITIVE);

    private DownloadSizeCheck() {}

    // Only compare a complete set of numbered pages. Covers and metadata are not gallery images.
    public static double ratio(UniFile directory, int pages, String size) {
        if (directory == null || pages <= 0 || size == null) return 0;
        Matcher match = SIZE.matcher(size.trim());
        if (!match.matches()) return 0;
        int power = " KMGT".indexOf(match.group(2).toUpperCase(java.util.Locale.ROOT));
        double expected = Double.parseDouble(match.group(1).replace(",", ""))
                * Math.pow(match.group(3).isEmpty() ? 1000 : 1024, power);
        if (expected <= 0) return 0;
        UniFile[] files = directory.listFiles();
        if (files == null || files.length < pages) return 0;
        BitSet seen = new BitSet(pages);
        long bytes = 0;
        for (UniFile file : files) {
            if (Thread.currentThread().isInterrupted()) return 0;
            String name = file.getName();
            if (name == null) return 0;
            Matcher page = PAGE.matcher(name);
            if (!page.matches()) continue;
            int number = Integer.parseInt(page.group(1));
            if (number < 1 || number > pages || seen.get(number - 1) || !file.isFile()) return 0;
            long length = file.length();
            if (length <= 0) return 0;
            seen.set(number - 1);
            bytes += length;
        }
        return seen.cardinality() == pages ? bytes / expected : 0;
    }
}
