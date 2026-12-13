package com.lms.hidratateapp.model.persistence;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.lms.hidratateapp.model.HydrationRules;

/** Los ajustes se guardan en un archivo distinto para cada UID autenticado. */
public final class HydrationPreferences {
    private static final String PREF_PREFIX = "hydration_preferences_user_";
    private static final String KEY_GOAL_ML = "daily_goal_ml";
    private static final String KEY_REMINDERS_ENABLED = "reminders_enabled";
    private static final String KEY_REMINDER_INTERVAL = "reminder_interval_minutes";
    private static final int DEFAULT_GOAL_ML = 2000;

    private HydrationPreferences() { }

    private static String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            throw new IllegalStateException("No hay una sesión autenticada");
        }
        return user.getUid();
    }

    static SharedPreferences forUid(Context context, String uid) {
        if (uid == null || uid.trim().isEmpty()) {
            throw new IllegalArgumentException("UID inválido");
        }
        return context.getSharedPreferences(PREF_PREFIX + uid, Context.MODE_PRIVATE);
    }

    public static boolean remindersEnabled(Context context) {
        return remindersEnabled(context, currentUid());
    }

    public static boolean remindersEnabled(Context context, String uid) {
        return forUid(context, uid).getBoolean(KEY_REMINDERS_ENABLED, false);
    }

    public static void saveRemindersEnabled(Context context, boolean enabled) {
        saveRemindersEnabled(context, currentUid(), enabled);
    }

    public static void saveRemindersEnabled(Context context, String uid, boolean enabled) {
        forUid(context, uid).edit().putBoolean(KEY_REMINDERS_ENABLED, enabled).apply();
    }

    public static int getReminderInterval(Context context) {
        return getReminderInterval(context, currentUid());
    }

    public static int getReminderInterval(Context context, String uid) {
        int minutes = forUid(context, uid).getInt(KEY_REMINDER_INTERVAL, 60);
        return minutes == 30 ? 30 : 60;
    }

    public static void saveReminderInterval(Context context, int minutes) {
        saveReminderInterval(context, currentUid(), minutes);
    }

    public static void saveReminderInterval(Context context, String uid, int minutes) {
        if (minutes != 30 && minutes != 60) {
            throw new IllegalArgumentException("Intervalo inválido");
        }
        forUid(context, uid).edit().putInt(KEY_REMINDER_INTERVAL, minutes).apply();
    }

    public static int getDailyGoal(Context context) {
        return getDailyGoal(context, currentUid());
    }

    public static int getDailyGoal(Context context, String uid) {
        int goal = forUid(context, uid).getInt(KEY_GOAL_ML, DEFAULT_GOAL_ML);
        return HydrationRules.validGoal(goal) ? goal : DEFAULT_GOAL_ML;
    }

    public static void saveDailyGoal(Context context, int value) {
        saveDailyGoal(context, currentUid(), value);
    }

    public static void saveDailyGoal(Context context, String uid, int value) {
        if (!HydrationRules.validGoal(value)) {
            throw new IllegalArgumentException("Meta diaria inválida");
        }
        forUid(context, uid).edit().putInt(KEY_GOAL_ML, value).apply();
    }
}
