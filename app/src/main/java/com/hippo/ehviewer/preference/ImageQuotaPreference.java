package com.hippo.ehviewer.preference;

import android.content.Context;
import android.util.AttributeSet;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;

import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.EhRequest;
import com.hippo.ehviewer.client.data.HomeDetail;

public class ImageQuotaPreference extends Preference {
    private HomeDetail detail;
    private AlertDialog dialog;
    private boolean loading;
    private long[] funds;
    private int fundsRequest;

    public ImageQuotaPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        if (Settings.isLogin()) load(false);
    }

    @Override protected void onClick() {
        super.onClick();
        dialog = new AlertDialog.Builder(getContext()).setTitle(R.string.image_quota_title)
                .setMessage(R.string.please_wait)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.image_quota_reset, null).create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> reset());
            loadFunds();
            load(false);
        });
        dialog.show();
    }

    private void load(boolean reset) {
        if (loading) return;
        if (!Settings.isLogin()) {
            if (dialog != null && dialog.isShowing()) dialog.setMessage(getContext().getString(R.string.download_subscription_login));
            return;
        }
        loading = true;
        if (dialog != null && dialog.isShowing()) {
            dialog.setMessage(getContext().getString(R.string.please_wait));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        }
        EhRequest request = new EhRequest().setMethod(reset ? EhClient.METHOD_RESET_LIMIT : EhClient.METHOD_GET_HOME)
                .setCallback(new EhClient.Callback<HomeDetail>() {
                    @Override public void onSuccess(HomeDetail result) {
                        loading = false;
                        detail = result;
                        if (reset) loadFunds();
                        setSummary(result.getImageLimits(getContext()));
                        bind();
                    }
                    @Override public void onFailure(Exception e) {
                        loading = false;
                        if (dialog != null && dialog.isShowing()) {
                            dialog.setMessage(e.getLocalizedMessage());
                            if (detail != null) dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(detail.resetCost() > 0);
                        }
                    }
                    @Override public void onCancel() { loading = false; }
                });
        if (reset) request.setArgs(detail.isIpBased());
        EhApplication.getEhClient(getContext()).execute(request);
    }

    private void bind() {
        if (detail == null || dialog == null || !dialog.isShowing()) return;
        String cost = detail.resetCost() < 0 ? getContext().getString(R.string.unknown)
                : getContext().getString(detail.isIpBased() ? R.string.image_quota_unlock_cost : R.string.reset_cost, detail.getResetCost());
        String balance = funds == null ? getContext().getString(R.string.image_funds_unavailable)
                : getContext().getString(R.string.image_funds_balance, funds[1], funds[0]);
        dialog.setMessage(detail.getImageLimits(getContext()) + "\n" + cost + "\n" + balance);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(detail.isIpBased() ? R.string.image_quota_unlock : R.string.image_quota_reset);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!loading && detail.resetCost() > 0);
    }

    private void reset() {
        if (!loading && detail != null && detail.resetCost() > 0) load(true);
    }

    private void loadFunds() {
        if (!Settings.isLogin()) return;
        int requestId = ++fundsRequest;
        funds = null;
        EhRequest request = new EhRequest().setMethod(EhClient.METHOD_GET_FUNDS)
                .setCallback(new EhClient.Callback<long[]>() {
                    @Override public void onSuccess(long[] result) { if (requestId == fundsRequest) { funds = result; bind(); } }
                    @Override public void onFailure(Exception e) { if (requestId == fundsRequest) { funds = null; bind(); } }
                    @Override public void onCancel() { if (requestId == fundsRequest) { funds = null; bind(); } }
                });
        EhApplication.getEhClient(getContext()).execute(request);
    }
}
