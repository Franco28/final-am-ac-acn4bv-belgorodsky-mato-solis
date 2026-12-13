package com.lms.hidratateapp.controller;

import android.util.Patterns;
import androidx.annotation.NonNull;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.lms.hidratateapp.R;
import com.lms.hidratateapp.model.repository.UserProfileRepository;

public final class AuthController {
    public interface Listener {
        void invalid(int field, int message);
        void setLoading(boolean loading);
        void message(int message);
        void openMainScreen();
    }

    private final FirebaseAuth firebaseAuth = FirebaseAuth.getInstance();
    private Listener listener;
    private boolean busy;

    private int pendingMessage;

    public void attach(Listener listener) {
        this.listener = listener;
        listener.setLoading(busy);
        if (pendingMessage != 0) {
            listener.message(pendingMessage);
            pendingMessage = 0;
        }
    }
    public boolean readyToEnter() { return !busy && firebaseAuth.getCurrentUser() != null; }
    public void close() { listener = null; }

    private void complete(int message, boolean success) {
        busy = false;
        if (listener == null) {
            pendingMessage = message;
            return;
        }
        listener.setLoading(false);
        if (message != 0) listener.message(message);
        if (success) listener.openMainScreen();
    }

    public void signIn(String email, String password) {
        if (busy || listener == null) return;
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            listener.invalid(R.id.etLoginEmail, R.string.auth_error_email);
            return;
        }
        if (password.isEmpty()) {
            listener.invalid(R.id.etLoginPassword, R.string.auth_error_password);
            return;
        }

        busy = true;
        listener.setLoading(true);
        firebaseAuth.signInWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
            FirebaseUser user = task.isSuccessful() ? task.getResult().getUser() : null;
            boolean success = user != null && user.getUid().equals(firebaseAuth.getUid());
            complete(success ? 0 : signInErrorMessage(task.getException()), success);
        });
    }

    private int signInErrorMessage(Exception error) {
        if (error instanceof FirebaseNetworkException) {
            return R.string.auth_error_sign_in_network;
        }
        if (error instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) error).getErrorCode();
            if (code.contains("TOO_MANY_REQUESTS") || code.contains("TOO_MANY_ATTEMPTS")) {
                return R.string.auth_error_sign_in_rate_limited;
            }
        }
        if (error instanceof FirebaseAuthInvalidCredentialsException
                || error instanceof FirebaseAuthInvalidUserException) {
            return R.string.auth_error_sign_in_credentials;
        }
        return R.string.auth_error_sign_in;
    }

    public void register(String name, String email, String password, String confirmation) {
        if (busy || listener == null) return;
        if (!UserProfileRepository.validDisplayName(name)) {
            listener.invalid(R.id.etRegisterName, R.string.profile_name_rules);
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            listener.invalid(R.id.etRegisterEmail, R.string.auth_error_email);
            return;
        }
        if (password.length() < 6) {
            listener.invalid(R.id.etRegisterPassword, R.string.auth_error_password_length);
            return;
        }
        if (!password.equals(confirmation)) {
            listener.invalid(R.id.etRegisterConfirm, R.string.auth_error_password_mismatch);
            return;
        }

        busy = true;
        listener.setLoading(true);
        firebaseAuth.createUserWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                complete(registrationErrorMessage(task.getException()), false);
                return;
            }
            FirebaseUser user = task.getResult().getUser();
            if (user == null || !user.getUid().equals(firebaseAuth.getUid())) {
                complete(R.string.auth_error_register, false);
                return;
            }
            user.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name).build())
                    .addOnCompleteListener(update -> {
                        if (!user.getUid().equals(firebaseAuth.getUid())) {
                            complete(R.string.auth_error_register, false);
                            return;
                        }
                        if (!update.isSuccessful() && listener != null)
                            listener.message(R.string.auth_register_profile_warning);
                        new UserProfileRepository().createCurrentProfile(user.getUid(), name,
                                new UserProfileRepository.SaveCallback() {
                                    public void onSaved() { complete(0, true); }
                                    public void onError(@NonNull Exception error) {
                                        complete(R.string.profile_creation_error, true);
                                    }
                                });
                    });
        });
    }

    private int registrationErrorMessage(Exception error) {
        if (error instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) error).getErrorCode();
            switch (code) {
                case "ERROR_OPERATION_NOT_ALLOWED":
                case "CONFIGURATION_NOT_FOUND":
                    return R.string.auth_error_register_provider_disabled;
                case "ERROR_EMAIL_ALREADY_IN_USE":
                    return R.string.auth_error_register_email_in_use;
                case "ERROR_INVALID_EMAIL":
                    return R.string.auth_error_email;
                case "ERROR_WEAK_PASSWORD":
                    return R.string.auth_error_password_length;
                case "ERROR_TOO_MANY_REQUESTS":
                    return R.string.auth_error_register_rate_limited;
                default:
                    return R.string.auth_error_register;
            }
        }
        if (error instanceof FirebaseNetworkException) {
            return R.string.auth_error_register_network;
        }
        return R.string.auth_error_register;
    }

}
