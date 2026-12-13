package com.lms.hidratateapp.controller;

import java.util.List;
import com.lms.hidratateapp.model.HydrationTip;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import com.google.firebase.auth.FirebaseAuth;
import com.lms.hidratateapp.model.WaterArticle;
import com.lms.hidratateapp.model.persistence.WaterArticleCache;
import com.lms.hidratateapp.model.repository.WaterArticleRepository;
import com.lms.hidratateapp.service.WaterImageLoader;
import com.lms.hidratateapp.model.repository.HydrationTipRepository;
import java.io.IOException;

public final class TipsController {
    public interface Listener {
        void tipsLoading();
        void tipsLoaded(List<HydrationTip> tips);
        void tipsFailed();
        void loading();
        void content(String text, boolean cached);
        void image(Bitmap bitmap);
    }
    private final Context context;
    private final String uid;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;
    private int requestVersion;
    private final HydrationTipRepository tipRepository = new HydrationTipRepository();
    private boolean tipsLoading;
    private int tipsVersion;

    public void loadTips() {
        if (tipsLoading || !hasActiveSession()) return;
        tipsLoading = true;
        int version = ++tipsVersion;
        listener.tipsLoading();
        tipRepository.load(new HydrationTipRepository.Listener() {
            @Override
            public void onSuccess(List<HydrationTip> tips) {
                if (version != tipsVersion || !hasActiveSession()) return;
                tipsLoading = false;
                listener.tipsLoaded(tips);
            }

            @Override
            public void onError(Exception error) {
                if (version != tipsVersion || !hasActiveSession()) return;
                tipsLoading = false;
                Log.w("HidrateAPP", "No se pudieron cargar los consejos", error);
                listener.tipsFailed();
            }
        });
    }

    private final WaterArticleRepository articleRepository = new WaterArticleRepository();
    private final WaterImageLoader imageLoader = new WaterImageLoader();

    public TipsController(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        uid = FirebaseAuth.getInstance().getUid();
    }

    public void loadArticle() {
        final int version = ++requestVersion;
        articleRepository.cancel();
        cancelImage();
        listener.loading();

        articleRepository.load(new WaterArticleRepository.Listener() {
            @Override
            public void onSuccess(WaterArticle article) {
                main.post(() -> {
                    if (!isActive(version)) return;
                    listener.content(article.getContent(), false);
                    WaterArticleCache.save(context, article.getContent());
                    if (!article.getImageUrl().isEmpty()) {
                        loadImage(article.getImageUrl(), version);
                    }
                });
            }

            @Override
            public void onError(IOException error) {
                Log.w("HidrateAPP", "No se pudo cargar Wikipedia", error);
                main.post(() -> {
                    if (!isActive(version)) return;
                    listener.content(WaterArticleCache.load(context), true);
                });
            }
        });
    }

    private boolean isActive(int version) {
        return version == requestVersion && hasActiveSession();
    }

    private boolean hasActiveSession() {
        return listener != null && uid != null && uid.equals(FirebaseAuth.getInstance().getUid());
    }

    private void loadImage(String url, int version) {
        imageLoader.load(url, new WaterImageLoader.Listener() {
            @Override
            public void onSuccess(android.graphics.Bitmap bitmap) {
                main.post(() -> {
                    if (isActive(version)) listener.image(bitmap);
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

    public void close() {
        ++requestVersion;
        ++tipsVersion;
        articleRepository.close();
        cancelImage();
        imageLoader.close();
        listener = null;
    }
}
