package com.hippo.ehviewer.client.data;

import android.content.Context;

import com.hippo.ehviewer.R;

public class HomeDetail {

    private long used = -1L;
    private long total = -1L;
    private long resetCost = -1L;
    private boolean ipBased;
    private boolean ipRestricted;
    private long fromGalleryVisits = 0L;
    private long fromTorrentCompletions = 0L;
    private long fromArchiveDownloads = 0L;
    private long fromHentaiAtHome = 0L;
    private long currentModerationPower = 0L;

    public HomeDetail() {

    }

    public long getUsed() {
        return used;
    }

    public void setUsed(long used) {
        this.used = used;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public String getResetCost() {
        return withGp(resetCost);
    }

    public long resetCost() {
        return resetCost;
    }


    public void setResetCost(long resetCost) {
        this.resetCost = resetCost;
    }

    public String getFromGalleryVisits() {
        return withGp(fromGalleryVisits);
    }

    public void setFromGalleryVisits(long fromGalleryVisits) {
        this.fromGalleryVisits = fromGalleryVisits;
    }

    public String getFromTorrentCompletions() {
        return withGp(fromTorrentCompletions);
    }

    public void setFromTorrentCompletions(long fromTorrentCompletions) {
        this.fromTorrentCompletions = fromTorrentCompletions;
    }

    public String getFromArchiveDownloads() {
        return withGp(fromArchiveDownloads);
    }

    public void setFromArchiveDownloads(long fromArchiveDownloads) {
        this.fromArchiveDownloads = fromArchiveDownloads;
    }

    public String getFromHentaiAtHome() {
        return withGp(fromHentaiAtHome);
    }

    public void setFromHentaiAtHome(long fromHentaiAtHome) {
        this.fromHentaiAtHome = fromHentaiAtHome;
    }

    public String getCurrentModerationPower() {
        return Long.toString(currentModerationPower);
    }

    public void setCurrentModerationPower(long currentModerationPower) {
        this.currentModerationPower = currentModerationPower;
    }

    public String getImageLimits(Context context) {
        if (used >= 0 && total >= 0) {
            String quota = context.getString(R.string.image_browsing_quota, used, total);
            if (!ipBased) return quota;
            return quota + "\n" + context.getString(ipRestricted ? R.string.image_quota_ip_restricted : R.string.image_quota_ip_normal);
        }
        if (ipBased) {
            return context.getString(ipRestricted ? R.string.image_browsing_restricted : R.string.image_browsing_normal);
        }
        return context.getString(R.string.image_browsing_unknown);
    }

    public void setIpBased(boolean ipBased) { this.ipBased = ipBased; }
    public boolean isIpBased() { return ipBased; }
    public boolean isIpRestricted() { return ipRestricted; }
    public void setIpRestricted(boolean restricted) { ipRestricted = restricted; }

    private String withGp(long l) {
        return l + " Gp";
    }
}
