package com.lms.hidratateapp.model.persistence;

import android.content.Context;
import android.content.SharedPreferences;

/** Copia local únicamente del texto público consultado. No contiene datos personales. */
public final class WaterArticleCache {
    private static final String PREFERENCES = "water_article_public_cache";
    private static final String CONTENT = "last_text";
    private static final String SAVED_AT = "saved_at";
    private static final int MAX_CACHED_CHARS = 16000;

    private WaterArticleCache() { }

    public static void save(Context context, String content) {
        if (content == null) return;
        String text = content.trim();
        if (text.isEmpty()) return;
        if (text.length() > MAX_CACHED_CHARS) {
            text = text.substring(0, MAX_CACHED_CHARS);
        }
        context.getApplicationContext()
                .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putString(CONTENT, text)
                .putLong(SAVED_AT, System.currentTimeMillis())
                .apply();
    }

    public static String load(Context context) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        return preferences.getString(CONTENT, "");
    }
}
