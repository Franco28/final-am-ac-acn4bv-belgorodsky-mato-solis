package com.lms.hidratateapp.service;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.lms.hidratateapp.ReminderReceiver;
import com.lms.hidratateapp.model.persistence.HydrationPreferences;

public final class ReminderScheduler {
    public static final String EXTRA_REMINDER_UID = "com.lms.hidratateapp.REMINDER_OWNER_UID";

    private ReminderScheduler() { }

    public static boolean canNotify(Context context) {
        return Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private static PendingIntent pendingIntent(Context context, String uid) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.putExtra(EXTRA_REMINDER_UID, uid);
        return PendingIntent.getBroadcast(context, 42, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void schedule(Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            cancel(context);
            return;
        }
        if (!HydrationPreferences.remindersEnabled(context, user.getUid()) || !canNotify(context)) {
            cancel(context);
            return;
        }
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) throw new IllegalStateException("AlarmManager no disponible");
        int minutes = HydrationPreferences.getReminderInterval(context, user.getUid());
        long interval = minutes * 60_000L;
        manager.setInexactRepeating(AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + interval,
                interval,
                pendingIntent(context, user.getUid()));
    }

    public static void cancel(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ReminderReceiver.class);
        PendingIntent existing = PendingIntent.getBroadcast(context, 42, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (existing != null) {
            if (manager != null) manager.cancel(existing);
            existing.cancel();
        }
    }
}
