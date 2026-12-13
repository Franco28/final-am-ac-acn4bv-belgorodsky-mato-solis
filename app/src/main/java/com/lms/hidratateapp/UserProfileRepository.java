package com.lms.hidratateapp;

import android.app.Activity;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;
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

    public interface SaveCallback {
        void onSaved();
        void onError(@NonNull Exception error);
    }

    public static boolean validDisplayName(String name) {
        if (name == null) return false;
        int length = name.trim().length();
        return length >= 2 && length <= 60;
    }

    /** Crea el perfil del usuario autenticado, sin guardar contraseñas. */
    public void createCurrentProfile(@NonNull Activity activity,
                                     @NonNull String displayName,
                                     @NonNull SaveCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.getEmail() == null) {
            callback.onError(new IllegalStateException("Falta una cuenta autenticada con correo."));
            return;
        }
        String name = displayName.trim();
        if (!validDisplayName(name)) {
            callback.onError(new IllegalArgumentException("El nombre debe tener entre 2 y 60 caracteres."));
            return;
        }

        String uid = user.getUid();
        Map<String, Object> profile = new HashMap<>();
        profile.put("displayName", name);
        profile.put("email", user.getEmail());
        profile.put("createdAt", FieldValue.serverTimestamp());

        com.google.firebase.firestore.DocumentReference document = db.collection("users").document(uid);
        db.runTransaction(transaction -> {
            if (!transaction.get(document).exists()) transaction.set(document, profile);
            return null;
        })
                .addOnSuccessListener(unused -> {
                    if (!activity.isDestroyed() && !activity.isFinishing() && stillSameUser(uid)) callback.onSaved();
                })
                .addOnFailureListener(error -> {
                    if (!activity.isDestroyed() && !activity.isFinishing() && stillSameUser(uid)) callback.onError(error);
                });
    }

    public interface UpdateCallback {
        void onSaved();
        void onSavedWithAuthWarning();
        void onError(@NonNull Exception error);
    }

    /** Modifica solo displayName; el servidor verifica UID y campos modificados. */
    public void updateCurrentDisplayName(@NonNull Activity activity,
                                         @NonNull String displayName,
                                         @NonNull UpdateCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            callback.onError(new IllegalStateException("No existe una sesión autenticada."));
            return;
        }
        String name = displayName.trim();
        if (!validDisplayName(name)) {
            callback.onError(new IllegalArgumentException("Nombre inválido."));
            return;
        }
        String uid = user.getUid();
        com.google.firebase.firestore.DocumentReference document = db.collection("users").document(uid);
        db.runTransaction(transaction -> {
            transaction.update(document, "displayName", name);
            return null;
        })
                .addOnSuccessListener(unused -> {
                    if (!stillSameUser(uid)) return;
                    UserProfileChangeRequest change = new UserProfileChangeRequest.Builder()
                            .setDisplayName(name).build();
                    user.updateProfile(change).addOnCompleteListener(activity, task -> {
                        if (!stillSameUser(uid)) return;
                        if (task.isSuccessful()) callback.onSaved();
                        else callback.onSavedWithAuthWarning();
                    });
                })
                .addOnFailureListener(activity, error -> {
                    if (stillSameUser(uid)) callback.onError(error);
                });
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
                    if (!stillSameUser(uid)) return;
                    if (!snapshot.exists()) {
                        callback.onMissing();
                        return;
                    }
                    String name = nonNullString(snapshot, "displayName");
                    String email = nonNullString(snapshot, "email");
                    if (!validDisplayName(name) || !email.equals(user.getEmail())) {
                        callback.onError(new IllegalStateException("Los datos del perfil son inválidos."));
                        return;
                    }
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
        Object value = snapshot.get(field);
        return value instanceof String ? (String) value : "";
    }
}
