package com.hippo.ehviewer.client.parser;

import android.util.Log;

import com.hippo.ehviewer.Analytics;
import com.hippo.ehviewer.client.data.HomeDetail;
import com.hippo.ehviewer.client.exception.EhException;
import com.hippo.lib.yorozuya.NumberUtils;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EhHomeParser {
    private static final String TAG = "EhHomeParser";

    private static final String HOME_BOX = "homebox";


    /**
     * 个人详情页数据处理
     *
     * @param body 传入原始个人中心html数据
     * @return 返回从html数据中提取的有用数据
     */
    public static HomeDetail parse(String body) throws EhException {

        HomeDetail homeDetail = new HomeDetail();

        try {
            Document document = Jsoup.parse(body);
            Elements homeBoxes = document.getElementsByClass(HOME_BOX);

            if (homeBoxes.isEmpty()) {
                return homeDetail;
            }
            Element imageLimits = homeBoxes.get(0);
            parseImageLimits(imageLimits, homeDetail);
            Element totalGpGained = homeBoxes.get(2);
            parseTotalGpGained(totalGpGained, homeDetail);
            Element moderationPower = homeBoxes.get(4);
            parseModerationPower(moderationPower, homeDetail);
        } catch (Exception e ) {
            Log.e(TAG, "数据结构错误");
            Analytics.recordException(e);
        }

        return homeDetail;
    }

    private static void parseModerationPower(Element moderationPower, HomeDetail homeDetail) {
        Element tableRow = moderationPower.getAllElements().get(0).child(0);
        Elements rows = tableRow.children();
        long power = NumberUtils.parseLongSafely(rows.get(0).child(0).child(0)
                .child(1).text().replaceAll(",",""), -1L);
        homeDetail.setCurrentModerationPower(power);
    }

    private static void parseTotalGpGained(Element totalGpGained, HomeDetail homeDetail) {
        Element table = totalGpGained.getAllElements().get(0);
        Element rows = table.child(0).child(0);
        long galleryVisits = NumberUtils.parseLongSafely(rows.child(0).child(0).text()
                .replaceAll(",",""), -1L);
        long torrentCompletions = NumberUtils.parseLongSafely(rows.child(1).child(0).text()
                .replaceAll(",",""), -1L);
        long archiveDownloads = NumberUtils.parseLongSafely(rows.child(2).child(0).text()
                .replaceAll(",",""), -1L);
        long hentaiAtHome = NumberUtils.parseLongSafely(rows.child(3).child(0).text()
                .replaceAll(",",""), -1L);

        homeDetail.setFromGalleryVisits(galleryVisits);
        homeDetail.setFromTorrentCompletions(torrentCompletions);
        homeDetail.setFromArchiveDownloads(archiveDownloads);
        homeDetail.setFromHentaiAtHome(hentaiAtHome);
    }

    private static void parseImageLimits(Element imageLimits, HomeDetail homeDetail) {
        String text = imageLimits.text();
        Elements values = imageLimits.select("p > strong");
        if (values.size() == 3 || (values.size() == 2 && values.get(0).parent() == values.get(1).parent())) {
            long used = NumberUtils.parseLongSafely(values.get(0).text().replace(",", ""), -1L);
            long total = NumberUtils.parseLongSafely(values.get(1).text().replace(",", ""), -1L);
            if (used >= 0 && total >= 0) {
                homeDetail.setUsed(used);
                homeDetail.setTotal(total);
                if (values.size() == 3) {
                    homeDetail.setResetCost(NumberUtils.parseLongSafely(values.get(2).text().replace(",", ""), -1L));
                }
            }
        } else if (values.size() == 1 && imageLimits.selectFirst("input[name=reset_imagelimit]") != null) {
            long cost = NumberUtils.parseLongSafely(values.get(0).text().replace(",", ""), -1L);
            if (cost >= 0) {
                homeDetail.setIpBased(true);
                homeDetail.setIpRestricted(text.contains("your IP is currently restricted to lower-resolution images"));
                homeDetail.setResetCost(cost);
            }
        }
        Matcher quota = Pattern.compile("You are currently at ([0-9,]+) towards (?:your account limit|a limit) of ([0-9,]+)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (quota.find()) {
            homeDetail.setUsed(NumberUtils.parseLongSafely(getGroupIntString(1, quota), -1L));
            homeDetail.setTotal(NumberUtils.parseLongSafely(getGroupIntString(2, quota), -1L));
        }
        Matcher cost = Pattern.compile("(?:Reset Cost:|reset your image quota by spending) *([0-9,]+) *GP", Pattern.CASE_INSENSITIVE).matcher(text);
        if (cost.find()) homeDetail.setResetCost(NumberUtils.parseLongSafely(getGroupIntString(1, cost), -1L));
    }

    private static String getGroupIntString(int index,Matcher matcher){
        String groupS = matcher.group(index);
        if (groupS!=null){
            return groupS.replaceAll(",","");
        }
        return "0";
    }

}
