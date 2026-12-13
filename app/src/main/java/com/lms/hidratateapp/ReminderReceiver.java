package com.lms.hidratateapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.lms.hidratateapp.model.persistence.HydrationPreferences;
import com.lms.hidratateapp.service.ReminderNotifier;
import com.lms.hidratateapp.service.ReminderScheduler;

public final class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || intent == null) return;
        String ownerUid = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_UID);
        if (ownerUid == null || !ownerUid.equals(user.getUid())) return;
        if (HydrationPreferences.remindersEnabled(context, ownerUid)) {
            ReminderNotifier.show(context);
        }
    }
}
