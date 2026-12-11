package com.lms.hidratateapp;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;


public final class TipsActivity extends AppCompatActivity {
    private static final String ARTICLE_URL = "https://es.wikipedia.org/wiki/Agua";

    private final WaterArticleRepository articleRepository = new WaterArticleRepository();
    private final WaterImageLoader imageLoader = new WaterImageLoader();

    private TextView infoText;
    private ImageView infoImage;
    private ProgressBar loadingIndicator;
    private TextView cacheStatus;
    private Button retryButton;
    private int requestVersion = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AuthSessionGuard.requireAuthenticated(this)) return;
        setContentView(R.layout.activity_tips);

        infoText = findViewById(R.id.tvTipsContent);
        infoImage = findViewById(R.id.ivTipsImage);
        loadingIndicator = findViewById(R.id.tipsLoadingIndicator);
        cacheStatus = findViewById(R.id.tvTipsCacheStatus);
        retryButton = findViewById(R.id.btnRetryTips);
        Button sourceButton = findViewById(R.id.btnOpenTipsSource);
        Button backButton = findViewById(R.id.btnTipsBack);

        retryButton.setOnClickListener(view -> loadArticle());
        backButton.setOnClickListener(view -> finish());
        sourceButton.setOnClickListener(view -> {
            Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(ARTICLE_URL));
            if (browser.resolveActivity(getPackageManager()) != null) {
                startActivity(browser);
            } else {
                Toast.makeText(this, R.string.tips_error, Toast.LENGTH_SHORT).show();
            }
        });
        loadArticle();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!isFinishing()) AuthSessionGuard.requireAuthenticated(this);
    }

    private void loadArticle() {
        final int version = ++requestVersion;
        articleRepository.cancel();
        cancelImage();
        infoText.setText(R.string.tips_loading);
        cacheStatus.setVisibility(View.GONE);
        infoImage.setImageResource(R.drawable.ic_drop);
        showLoading(true);

        articleRepository.load(new WaterArticleRepository.Listener() {
            @Override
            public void onSuccess(WaterArticle article) {
                runOnUiThread(() -> {
                    if (!isActive(version)) return;
                    showLoading(false);
                    infoText.setText(article.getContent());
                    cacheStatus.setText(R.string.tips_online_content);
                    cacheStatus.setVisibility(View.VISIBLE);
                    WaterArticleCache.save(getApplicationContext(), article.getContent());
                    if (!article.getImageUrl().isEmpty()) {
                        loadImage(article.getImageUrl(), version);
                    }
                });
            }

            @Override
            public void onError(IOException error) {
                Log.w("HidrateAPP", "No se pudo cargar Wikipedia", error);
                runOnUiThread(() -> {
                    if (!isActive(version)) return;
                    showLoading(false);
                    String cachedText = WaterArticleCache.load(getApplicationContext());
                    if (!cachedText.isEmpty()) {
                        infoText.setText(cachedText);
                        cacheStatus.setText(R.string.tips_offline_content);
                        cacheStatus.setVisibility(View.VISIBLE);
                    } else {
                        infoText.setText(getString(R.string.tips_error)
                                + "\n\n" + getString(R.string.tips_fallback));
                        cacheStatus.setVisibility(View.GONE);
                    }
                });
            }
        });
    }

    private void showLoading(boolean loading) {
        loadingIndicator.setVisibility(loading ? View.VISIBLE : View.GONE);
        retryButton.setEnabled(!loading);
    }

    private boolean isActive(int version) {
        return version == requestVersion && !isFinishing() && !isDestroyed();
    }

    private void loadImage(String url, int version) {
        imageLoader.load(url, new WaterImageLoader.Listener() {
            @Override
            public void onSuccess(android.graphics.Bitmap bitmap) {
                runOnUiThread(() -> {
                    if (isActive(version)) infoImage.setImageBitmap(bitmap);
                });
            }

            @Override
            public void onFailure(IOException error) {
                Log.w("HidrateAPP", "No se pudo cargar la imagen de Wikipedia", error);
                // Se conserva la gota como imagen de respaldo.
            }
        });
    }

    private void cancelImage() {
        imageLoader.cancel();
    }

    @Override
    protected void onDestroy() {
        ++requestVersion;
        articleRepository.close();
        cancelImage();
        imageLoader.close();
        super.onDestroy();
    }
}
