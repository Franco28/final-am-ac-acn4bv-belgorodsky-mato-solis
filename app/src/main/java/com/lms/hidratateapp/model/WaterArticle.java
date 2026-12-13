package com.lms.hidratateapp.model;

/** Datos públicos del artículo recibido de Wikipedia. */
public final class WaterArticle {
    private final String content;
    private final String imageUrl;

    public WaterArticle(String content, String imageUrl) {
        this.content = content;
        this.imageUrl = imageUrl;
    }

    public String getContent() {
        return content;
    }

    public String getImageUrl() {
        return imageUrl;
    }
}
