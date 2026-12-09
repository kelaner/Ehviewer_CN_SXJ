package com.hippo.ehviewer.client.parser;

import com.hippo.ehviewer.client.exception.EhException;
import org.jsoup.Jsoup;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class FundsParser {
    private static final Pattern FUNDS = Pattern.compile("Available: *([0-9,]+) *Credits.*?Available: *([0-9,]+) *kGP", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private FundsParser() { }

    /** Returns credits and the lower bound of the GP balance, respectively. */
    public static long[] parse(String html) throws EhException {
        Matcher matcher = FUNDS.matcher(Jsoup.parse(html).text());
        if (!matcher.find()) throw new EhException("Unable to parse funds");
        try {
            long credits = Long.parseLong(matcher.group(1).replace(",", ""));
            long kgp = Long.parseLong(matcher.group(2).replace(",", ""));
            if (kgp > Long.MAX_VALUE / 1000) throw new NumberFormatException("GP overflow");
            return new long[]{credits, kgp * 1000L};
        } catch (NumberFormatException e) {
            throw new EhException("Unable to parse funds", e);
        }
    }
}
