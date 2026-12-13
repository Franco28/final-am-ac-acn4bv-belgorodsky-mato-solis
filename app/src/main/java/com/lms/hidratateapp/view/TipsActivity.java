package com.lms.hidratateapp.view;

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
        controller.loadArticle();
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
