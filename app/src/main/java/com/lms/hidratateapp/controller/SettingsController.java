package com.lms.hidratateapp.controller;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import com.google.firebase.auth.FirebaseAuth;
import com.lms.hidratateapp.model.HydrationRules;
import com.lms.hidratateapp.model.persistence.HydrationPreferences;
import com.lms.hidratateapp.model.persistence.WaterDatabaseHelper;
import com.lms.hidratateapp.model.repository.UserProfileRepository;
import com.lms.hidratateapp.service.ReminderScheduler;

public final class SettingsController {
    private final Context context;
    private final String uid;
    private final WaterDatabaseHelper database;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final UserProfileRepository profiles = new UserProfileRepository();
    private Listener listener;
    private int profileVersion;

    public interface Listener {
        void legacyCount(int count);
        void imported(int count);
        void importError();
        void loaded(UserProfileRepository.Profile profile);
        void missing();
        void profileError();
        void saved();
        void savedWithWarning();
        void saveError();
        void recovered();
        void recoverError();
    }

    public SettingsController(Context context, String uid, Listener listener) {
        this.context = context.getApplicationContext();
        this.uid = uid;
        this.listener = listener;
        database = new WaterDatabaseHelper(this.context);
    }

    private boolean sameAccount() { return uid.equals(FirebaseAuth.getInstance().getUid()); }
    private boolean active(int version) {
        return listener != null && version == profileVersion && sameAccount();
    }

    public void legacy(boolean claim) {
        if (!sameAccount()) return;
        WaterDatabaseHelper.execute(() -> {
            try {
                if (!sameAccount()) return;
                int count = claim ? database.claimLegacyRecords(uid) : database.countLegacyRecords();
                main.post(() -> {
                    if (listener == null || !sameAccount()) return;
                    if (claim) listener.imported(count);
                    else listener.legacyCount(count);
                });
            } catch (RuntimeException error) {
                Log.e("HidrateAPP", "Error al consultar registros antiguos", error);
                main.post(() -> {
                    if (claim && listener != null && sameAccount()) listener.importError();
                });
            }
        });
    }

    public void close() {
        listener = null;
        WaterDatabaseHelper.execute(database::close);
    }

    public int goal() { return HydrationPreferences.getDailyGoal(context, uid); }
    public int adjustedGoal(int current, int increment) {
        int updated = current + increment;
        return HydrationRules.validGoal(updated) ? updated : current;
    }
    public void saveGoal(int goal) {
        if (sameAccount()) HydrationPreferences.saveDailyGoal(context, uid, goal);
    }
    public int interval() { return HydrationPreferences.getReminderInterval(context, uid); }
    public boolean remindersEnabled() {
        return HydrationPreferences.remindersEnabled(context, uid) && ReminderScheduler.canNotify(context);
    }
    public void interval(int minutes) {
        if (!sameAccount() || interval() == minutes) return;
        HydrationPreferences.saveReminderInterval(context, uid, minutes);
        if (remindersEnabled()) ReminderScheduler.schedule(context);
    }
    public void reminders(boolean enabled) {
        if (!sameAccount()) return;
        HydrationPreferences.saveRemindersEnabled(context, uid, enabled);
        if (enabled) ReminderScheduler.schedule(context);
        else ReminderScheduler.cancel(context);
    }
    public void signOut() {
        if (!sameAccount()) return;
        ReminderScheduler.cancel(context);
        androidx.core.app.NotificationManagerCompat.from(context).cancelAll();
        FirebaseAuth.getInstance().signOut();
    }

    public void loadCurrentProfile() {
        if (!sameAccount()) return;
        int version = ++profileVersion;
        profiles.loadCurrentProfile(uid, new UserProfileRepository.LoadCallback() {
            @Override
            public void onLoaded(@NonNull UserProfileRepository.Profile profile) {
                if (active(version)) listener.loaded(profile);
            }

            @Override
            public void onMissing() {
                if (active(version)) listener.missing();
            }

            @Override
            public void onError(@NonNull Exception error) {
                if (active(version)) listener.profileError();
            }
        });
    }

    public void updateCurrentDisplayName(String name) {
        if (!sameAccount()) return;
        int version = ++profileVersion;
        profiles.updateCurrentDisplayName(uid, name,
                new UserProfileRepository.UpdateCallback() {
                    @Override
                    public void onSaved() {
                        if (active(version)) listener.saved();
                    }

                    @Override
                    public void onSavedWithAuthWarning() {
                        if (active(version)) listener.savedWithWarning();
                    }

                    @Override
                    public void onError(@NonNull Exception error) {
                        if (active(version)) listener.saveError();
                    }
                });
    }

    public void createCurrentProfile(String defaultName) {
        if (!sameAccount()) return;
        int version = ++profileVersion;
        String displayName = FirebaseAuth.getInstance().getCurrentUser().getDisplayName();
        String name = UserProfileRepository.validDisplayName(displayName) ? displayName : defaultName;
        profiles.createCurrentProfile(uid, name,
                new UserProfileRepository.SaveCallback() {
                    @Override
                    public void onSaved() {
                        if (active(version)) listener.recovered();
                    }

                    @Override
                    public void onError(@NonNull Exception error) {
                        if (active(version)) listener.recoverError();
                    }
                });
    }
}
