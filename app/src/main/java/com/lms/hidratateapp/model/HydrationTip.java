package com.lms.hidratateapp.model;

public final class HydrationTip {
    private final String id;
    private final String title;
    private final String description;
    private final Number order;

    public HydrationTip(String id, String title, String description, Number order) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.order = order;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Number getOrder() { return order; }
}
