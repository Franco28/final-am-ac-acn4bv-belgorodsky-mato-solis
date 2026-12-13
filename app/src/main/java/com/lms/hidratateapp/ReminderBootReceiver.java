package com.lms.hidratateapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.lms.hidratateapp.service.ReminderScheduler;

public final class ReminderBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) ||
                Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            if (com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() == null) return;
            ReminderScheduler.schedule(context);
        }
    }
}
