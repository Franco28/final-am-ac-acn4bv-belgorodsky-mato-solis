package com.lms.hidratateapp.service;

import android.app.Activity;
import android.content.Intent;
import com.google.firebase.auth.FirebaseAuth;
import com.lms.hidratateapp.view.LoginActivity;

/** Protege las pantallas internas y evita volver a ellas después de cerrar sesión. */
public final class AuthSessionGuard {
    private AuthSessionGuard() { }

    public static boolean requireAuthenticated(Activity activity) {
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            return true;
        }
        if (!activity.isFinishing()) {
            Intent intent = new Intent(activity, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity.startActivity(intent);
            activity.finish();
        }
        return false;
    }
}
