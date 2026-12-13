package com.lms.hidratateapp.model;

public final class WaterRecord {
    public final long id;
    public final int amount;
    public final long timestamp;

    public WaterRecord(long id, int amount, long timestamp) {
        this.id = id;
        this.amount = amount;
        this.timestamp = timestamp;
    }
}
