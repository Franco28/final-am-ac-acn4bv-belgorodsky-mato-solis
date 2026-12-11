package com.lms.hidratateapp;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public final class TipsActivity extends AppCompatActivity {
    private static final String ARTICLE_URL = "https://es.wikipedia.org/wiki/Agua";
    private static final int MAX_IMAGE_BYTES = 3 * 1024 * 1024;

    private final WaterArticleRepository articleRepository = new WaterArticleRepository();
    private final OkHttpClient imageClient = new OkHttpClient.Builder()
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    private TextView infoText;
    private ImageView infoImage;
    private ProgressBar loadingIndicator;
    private Button retryButton;
    private Call imageCall;
    private int requestVersion = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AuthSessionGuard.requireAuthenticated(this)) return;
        setContentView(R.layout.activity_tips);

        infoText = findViewById(R.id.tvTipsContent);
        infoImage = findViewById(R.id.ivTipsImage);
        loadingIndicator = findViewById(R.id.tipsLoadingIndicator);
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
        infoImage.setImageResource(R.drawable.ic_drop);
        showLoading(true);

        articleRepository.load(new WaterArticleRepository.Listener() {
            @Override
            public void onSuccess(WaterArticle article) {
                runOnUiThread(() -> {
                    if (!isActive(version)) return;
                    showLoading(false);
                    infoText.setText(article.getContent());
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
                    infoText.setText(getString(R.string.tips_error)
                            + "\n\n" + getString(R.string.tips_fallback));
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
        Request request = new Request.Builder().url(url)
                .header("User-Agent", "HidrateAPP/1.0 (Aplicaciones Moviles; Android)")
                .build();
        imageCall = imageClient.newCall(request);
        Call call = imageCall;
        call.enqueue(new Callback() {
            @Override
            public void onFailure(Call ignored, IOException error) {
                if (!call.isCanceled()) Log.w("HidrateAPP", "Imagen no disponible", error);
            }

            @Override
            public void onResponse(Call ignored, Response response) {
                try (Response closeable = response) {
                    if (!response.isSuccessful() || response.body() == null) return;
                    long size = response.body().contentLength();
                    if (size > MAX_IMAGE_BYTES) return;
                    byte[] bytes;
                    try (InputStream stream = response.body().byteStream()) {
                        bytes = readLimited(stream, MAX_IMAGE_BYTES);
                    }
                    Bitmap image = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (image == null) return;
                    runOnUiThread(() -> {
                        if (isActive(version)) infoImage.setImageBitmap(image);
                    });
                } catch (IOException error) {
                    Log.w("HidrateAPP", "Error al leer imagen", error);
                }
            }
        });
    }

    private static byte[] readLimited(InputStream input, int maximum) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > maximum) {
                throw new IOException("Imagen demasiado grande");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private void cancelImage() {
        if (imageCall != null) imageCall.cancel();
        imageCall = null;
    }

    @Override
    protected void onDestroy() {
        ++requestVersion;
        articleRepository.close();
        cancelImage();
        imageClient.dispatcher().executorService().shutdown();
        imageClient.connectionPool().evictAll();
        super.onDestroy();
    }
}
