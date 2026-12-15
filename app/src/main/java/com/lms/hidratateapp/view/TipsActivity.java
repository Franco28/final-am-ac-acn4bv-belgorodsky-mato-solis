package com.lms.hidratateapp.view;

import java.util.List;
import com.lms.hidratateapp.model.HydrationTip;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import com.lms.hidratateapp.R;
import com.lms.hidratateapp.controller.TipsController;

public final class TipsActivity extends AccountActivity implements TipsController.Listener {
    private static final String ARTICLE_URL = "https://es.wikipedia.org/wiki/Agua";

    private TipsController controller;

    private TextView infoText;
    private ImageView infoImage;
    private ProgressBar loadingIndicator;
    private TextView cacheStatus;
    private Button retryButton;
    private android.widget.LinearLayout tipList;
    private ProgressBar tipProgress;
    private Button refreshTips;
    private TextView tipStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        controller = new TipsController(this, this);
        setContentView(R.layout.activity_tips);

        infoText = findViewById(R.id.tvTipsContent);
        infoImage = findViewById(R.id.ivTipsImage);
        loadingIndicator = findViewById(R.id.tipsLoadingIndicator);
        cacheStatus = findViewById(R.id.tvTipsCacheStatus);
        retryButton = findViewById(R.id.btnRetryTips);
        Button sourceButton = findViewById(R.id.btnOpenTipsSource);
        Button backButton = findViewById(R.id.btnTipsBack);

        retryButton.setOnClickListener(view -> controller.loadArticle());
        backButton.setOnClickListener(view -> finish());
        sourceButton.setOnClickListener(view -> {
            Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(ARTICLE_URL));
            try {
                startActivity(browser);
            } catch (android.content.ActivityNotFoundException error) {
                Toast.makeText(this, R.string.tips_error, Toast.LENGTH_SHORT).show();
            }
        });
        tipList = findViewById(R.id.tipList);
        tipProgress = findViewById(R.id.tipProgress);
        tipStatus = findViewById(R.id.tipStatus);
        refreshTips = findViewById(R.id.refreshTips);
        refreshTips.setOnClickListener(view -> controller.loadTips());
        controller.loadArticle();
        controller.loadTips();
    }

    @Override
    public void tipsLoading() {
        tipProgress.setVisibility(View.VISIBLE);
        tipStatus.setVisibility(View.GONE);
        refreshTips.setEnabled(false);
    }

    @Override
    public void tipsLoaded(List<HydrationTip> tips) {
        tipList.removeAllViews();
        if (tips.isEmpty()) {
            showLocalTips();
        } else {
            for (HydrationTip tip : tips) addTip(tip.getTitle(), tip.getDescription());
        }
        finishTipsLoad(tips.isEmpty() ? R.string.hydration_empty : 0);
    }

    private void addTip(String title, String description) {
        View row = getLayoutInflater().inflate(R.layout.item_hydration_tip, tipList, false);
        TextView titleView = row.findViewById(R.id.tipTitle);
        TextView descriptionView = row.findViewById(R.id.tipDescription);
        titleView.setText(title);
        descriptionView.setText(description);
        tipList.addView(row);
    }

    private void showLocalTips() {
        addTip(getString(R.string.tip_bottle_title), getString(R.string.tip_bottle_body));
        addTip(getString(R.string.tip_routine_title), getString(R.string.tip_routine_body));
        addTip(getString(R.string.tip_record_title), getString(R.string.tip_record_body));
    }

    @Override
    public void tipsFailed() {
        if (tipList.getChildCount() == 0) {
            showLocalTips();
            finishTipsLoad(R.string.hydration_local);
        } else {
            finishTipsLoad(R.string.hydration_error);
        }
    }

    private void finishTipsLoad(int message) {
        tipProgress.setVisibility(View.GONE);
        refreshTips.setEnabled(true);
        if (message != 0) tipStatus.setText(message);
        tipStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
    }

    public void loading() {
        infoText.setText(R.string.tips_loading);
        cacheStatus.setVisibility(View.GONE);
        infoImage.setImageResource(R.drawable.ic_drop);
        showLoading(true);
    }

    public void content(String text, boolean cached) {
        showLoading(false);
        if (text.isEmpty()) {
            infoText.setText(R.string.tips_fallback);
            cacheStatus.setVisibility(View.GONE);
        } else {
            infoText.setText(text);
            cacheStatus.setText(cached ? R.string.tips_offline_content : R.string.tips_online_content);
            cacheStatus.setVisibility(View.VISIBLE);
        }
    }

    public void image(android.graphics.Bitmap bitmap) { infoImage.setImageBitmap(bitmap); }

    private void showLoading(boolean loading) {
        loadingIndicator.setVisibility(loading ? View.VISIBLE : View.GONE);
        retryButton.setEnabled(!loading);
    }

    @Override
    protected void onDestroy() {
        if (controller != null) controller.close();
        super.onDestroy();
    }
}
