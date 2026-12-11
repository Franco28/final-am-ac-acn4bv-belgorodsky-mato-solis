package com.lms.hidratateapp;

import android.app.Activity;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

/** Operaciones del perfil de la cuenta autenticada en users/{uid}. */
public final class UserProfileRepository {

    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public interface LoadCallback {
        void onLoaded(@NonNull Profile profile);
        void onMissing();
        void onError(@NonNull Exception error);
    }

    public static final class Profile {
        public final String displayName;
        public final String email;

        private Profile(String displayName, String email) {
            this.displayName = displayName;
            this.email = email;
        }
    }

    /**
     * Solicita el documento al servidor: no confunde datos cacheados con una lectura
     * remota de Firestore. Requiere Firebase Auth y conexión a Internet.
     */
    public void loadCurrentProfile(@NonNull Activity activity, @NonNull LoadCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            callback.onError(new IllegalStateException("No existe una sesión autenticada."));
            return;
        }

        String uid = user.getUid();
        db.collection("users").document(uid).get(Source.SERVER)
                .addOnSuccessListener(activity, snapshot -> {
                    if (!stillSameUser(uid)) {
                        callback.onError(new IllegalStateException("La sesión cambió durante la consulta."));
                        return;
                    }
                    if (!snapshot.exists()) {
                        callback.onMissing();
                        return;
                    }
                    String name = nonNullString(snapshot, "displayName");
                    String email = nonNullString(snapshot, "email");
                    callback.onLoaded(new Profile(name, email));
                })
                .addOnFailureListener(activity, error -> {
                    if (stillSameUser(uid)) callback.onError(error);
                });
    }

    private boolean stillSameUser(@NonNull String expectedUid) {
        FirebaseUser user = auth.getCurrentUser();
        return user != null && expectedUid.equals(user.getUid());
    }

    private static String nonNullString(DocumentSnapshot snapshot, String field) {
        String value = snapshot.getString(field);
        return value == null ? "" : value;
    }
}
