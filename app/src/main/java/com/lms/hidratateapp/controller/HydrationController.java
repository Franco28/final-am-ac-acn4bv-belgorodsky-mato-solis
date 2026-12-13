package com.lms.hidratateapp.controller;

import android.util.Log;
import com.google.firebase.auth.FirebaseAuth;
import com.lms.hidratateapp.model.HydrationRules;
import com.lms.hidratateapp.model.WaterRecord;
import com.lms.hidratateapp.model.persistence.HydrationPreferences;
import com.lms.hidratateapp.model.persistence.WaterDatabaseHelper;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class HydrationController {
    public enum Event { LOADED, ADDED, DELETED }
    public interface Listener {
        void records(List<WaterRecord> today, int total, Event event, boolean reachedGoal);
        void dayChanged(long now);
        void error();
    }
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final android.content.Context context;
    private final WaterDatabaseHelper waterDatabase;
    private final String activeUid;
    private volatile Listener listener;
    private String activeDayKey;
    private int currentWater;

    public HydrationController(android.content.Context context, String uid, Listener listener) {
        this.context = context.getApplicationContext();
        this.waterDatabase = new WaterDatabaseHelper(this.context);
        this.activeUid = uid;
        this.listener = listener;
    }

    public int goal() { return HydrationPreferences.getDailyGoal(context, activeUid); }

    private boolean hasSameAccount() {
        return listener != null && activeUid.equals(FirebaseAuth.getInstance().getUid());
    }

    public void close() {
        listener = null;
        WaterDatabaseHelper.execute(waterDatabase::close);
    }

    public void addWater(int amount) {
        if (!hasSameAccount() || amount <= 0 || amount > HydrationRules.MAX_AMOUNT) return;
        refreshDay();
        final long timestamp = System.currentTimeMillis();
        final String requestedDay = dayKey(timestamp);
        WaterDatabaseHelper.execute(() -> {
            try {
                if (!activeUid.equals(FirebaseAuth.getInstance().getUid())) return;
                waterDatabase.insertRecord(activeUid, amount, timestamp);
                List<WaterRecord> today = waterDatabase.findRecordsForDay(activeUid, timestamp);
                main.post(() -> {
                    if (!canDisplay(requestedDay)) return;
                    publish(today, Event.ADDED);
                });
            } catch (RuntimeException exception) {
                handleDatabaseError(exception);
            }
        });
    }

    public void removeRecord(WaterRecord record) {
        if (!hasSameAccount() || refreshDay()) return;
        final long timestamp = System.currentTimeMillis();
        final String requestedDay = dayKey(timestamp);
        WaterDatabaseHelper.execute(() -> {
            try {
                if (!activeUid.equals(FirebaseAuth.getInstance().getUid()) || !requestedDay.equals(dayKey(System.currentTimeMillis()))
                        || !requestedDay.equals(dayKey(record.timestamp))) return;
                boolean deleted = waterDatabase.deleteRecord(activeUid, record.id);
                List<WaterRecord> today = waterDatabase.findRecordsForDay(activeUid, timestamp);
                main.post(() -> {
                    if (!canDisplay(requestedDay)) return;
                    publish(today, deleted ? Event.DELETED : Event.LOADED);
                });
            } catch (RuntimeException exception) {
                handleDatabaseError(exception);
            }
        });
    }

    public void loadTodayRecords() {
        final long timestamp = System.currentTimeMillis();
        final String requestedDay = dayKey(timestamp);
        if (!hasSameAccount()) return;
        WaterDatabaseHelper.execute(() -> {
            try {
                if (!activeUid.equals(FirebaseAuth.getInstance().getUid())) return;
                List<WaterRecord> today = waterDatabase.findRecordsForDay(activeUid, timestamp);
                main.post(() -> {
                    if (canDisplay(requestedDay)) publish(today, Event.LOADED);
                });
            } catch (RuntimeException exception) {
                handleDatabaseError(exception);
            }
        });
    }

    private void handleDatabaseError(RuntimeException exception) {
        Log.e("HidratateApp", "Error de almacenamiento local", exception);
        main.post(() -> {
            if (hasSameAccount()) {
                listener.error();
            }
        });
    }

    private void publish(List<WaterRecord> records, Event event) {
        int total = HydrationRules.total(records);
        int goal = goal();
        boolean reachedGoal = event == Event.ADDED && currentWater < goal && total >= goal;
        currentWater = total;
        listener.records(records, total, event, reachedGoal);
    }

    private boolean canDisplay(String requestedDay) {
        return hasSameAccount() && !refreshDay() && activeDayKey.equals(requestedDay);
    }

    private static String dayKey(long timestamp) {
        return new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date(timestamp))
                + java.util.TimeZone.getDefault().getID();
    }

    public boolean refreshDay() {
        long now = System.currentTimeMillis();
        String day = dayKey(now);
        if (day.equals(activeDayKey)) return false;
        activeDayKey = day;
        listener.dayChanged(now);
        publish(java.util.Collections.emptyList(), Event.LOADED);
        loadTodayRecords();
        return true;
    }

}
